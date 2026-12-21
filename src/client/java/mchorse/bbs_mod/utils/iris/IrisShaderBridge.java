package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.RenderPearlDraw;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.mixin.client.GlProgramAccessor;
import mchorse.bbs_mod.mixin.client.iris.ExtendedShaderAccessor;
import mchorse.bbs_mod.mixin.client.iris.ExtendedShaderVariantAccessor;
import mchorse.bbs_mod.mixin.client.iris.GlGraphicsShaderAccessor;
import mchorse.bbs_mod.mixin.client.iris.GlShaderBindingsAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureHandle;

import net.irisshaders.iris.backend.PipelineState;
import net.irisshaders.iris.gl.IrisRenderSystem;
import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.gl.blending.BlendMode;
import net.irisshaders.iris.gl.blending.BlendModeOverride;
import net.irisshaders.iris.opengl.GlGraphicsShader;
import net.irisshaders.iris.opengl.GlPipelineState;
import net.irisshaders.iris.opengl.GlRenderBackend;
import net.irisshaders.iris.opengl.GlShaderBindings;
import net.irisshaders.iris.pipeline.GraphicsBackend;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.programs.ExtendedShader;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.ShaderResourceLayout;
import net.irisshaders.iris.samplers.ProgramSamplers;
import net.irisshaders.iris.shaderpack.properties.ProgramDirectives;
import net.irisshaders.iris.targets.ColorAttachmentPlan;
import net.irisshaders.iris.targets.RenderFramebuffer;
import net.irisshaders.iris.targets.WorldRenderTargets;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.irisshaders.iris.uniforms.CommonUniforms;
import net.irisshaders.iris.uniforms.buffer.DrawUniforms;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.GlSampler;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import com.mojang.renderpearl.util.TextureViewAndSampler;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryStack;

import it.unimi.dsi.fastutil.objects.Object2IntMap;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * OpenGL adapter bridging Iris 1.12's {@link ExtendedShader} and {@link GlShaderBindings}
 * to BBS's {@link GlProgram}-based direct draw scopes ({@link ShaderDrawScope}, immediate
 * draws, color masks, text, and glow passes).
 */
public final class IrisShaderBridge
{
    private static final String[] ALBEDO_SAMPLER_NAMES = {"gtexture", "tex", "texture", "Sampler0"};

    private static final Map<GlShaderBindings, Handle> BY_BINDINGS = new WeakHashMap<>();
    private static final Map<GlProgram, Handle> BY_PROGRAM = new WeakHashMap<>();
    private static final Deque<ActiveDraw> ACTIVE_DRAWS = new ArrayDeque<>();

    private record Handle(
        GlProgram wrapper,
        ExtendedShader extendedShader,
        WorldRenderTargets.Phase phase,
        ExtendedShader.Variant variant,
        GlShaderBindings bindings,
        ProgramSamplers samplers,
        DrawUniforms uniforms,
        int albedoUnit
    )
    {}

    private record AttachmentState(int[] colorMasks, boolean[] blendEnabled, BlendMode[] blendModes)
    {}

    private record ActiveDraw(GlProgram program, Handle handle, int framebuffer, int[] defaultDrawBuffers, AttachmentState attachmentState)
    {}

    private IrisShaderBridge()
    {}

    /** Resolves an Iris 1.12 {@link ExtendedShader} to a non-owning {@link GlProgram} wrapper for the active phase. */
    public static GlProgram resolve(ExtendedShader extendedShader)
    {
        if (extendedShader == null || extendedShader.isClosed() || !GraphicsBackend.isOpenGL())
        {
            return null;
        }

        ExtendedShaderAccessor accessor = (ExtendedShaderAccessor) (Object) extendedShader;
        Map<WorldRenderTargets.Phase, ExtendedShader.Variant> variants = accessor.bbs$variants();

        if (variants == null || variants.isEmpty())
        {
            return null;
        }

        IrisRenderingPipeline parent = accessor.bbs$parent();
        WorldRenderTargets.Phase phase = selectPhase(variants, parent != null ? parent.getWorldTargetPhase() : WorldRenderTargets.Phase.OPAQUE);
        ExtendedShader.Variant variant = variants.get(phase);

        if (variant == null)
        {
            return null;
        }

        Map<PatchShaderType, String> sources = accessor.bbs$inputSources(List.of(accessor.bbs$vertexFormat()));
        ExtendedShader.PreparedShader prepared = accessor.bbs$prepareShader(variant, phase, sources);

        if (prepared == null || !(prepared.shader() instanceof GlGraphicsShader glShader))
        {
            return null;
        }

        GlGraphicsShaderAccessor glAccessor = (GlGraphicsShaderAccessor) (Object) glShader;
        GlShaderBindings bindings = glAccessor.bbs$shader();

        if (bindings == null)
        {
            return null;
        }

        bindings.finishCompilation();

        if (bindings.program <= 0)
        {
            return null;
        }

        Handle handle = BY_BINDINGS.get(bindings);

        if (handle == null || handle.phase != phase || handle.extendedShader != extendedShader)
        {
            GlProgram wrapper = GlProgramAccessor.bbs$create(bindings.program, extendedShader.getName());
            int albedoUnit = findAlbedoUnit(bindings);

            handle = new Handle(wrapper, extendedShader, phase, variant, bindings, glAccessor.bbs$resources(), glAccessor.bbs$uniforms(), albedoUnit);
            BY_BINDINGS.put(bindings, handle);
            BY_PROGRAM.put(wrapper, handle);
        }

        return handle.wrapper;
    }

    public static boolean isIrisProgram(GlProgram shader)
    {
        return shader != null && BY_PROGRAM.containsKey(shader);
    }

    /** Binds Iris's MRT render target, draw uniforms, UBOs, and samplers (including PBR companions) for a direct BBS draw. */
    public static boolean setupProgram(GlProgram shader, Matrix4f modelView, GpuBufferSlice dynamicTransforms)
    {
        return setupProgram(shader, modelView, dynamicTransforms, false);
    }

    /** Binds Iris's MRT render target, draw uniforms, UBOs, and samplers for a direct BBS draw. */
    public static boolean setupProgram(GlProgram shader, Matrix4f modelView, GpuBufferSlice dynamicTransforms, boolean preserveUnit0Sampler)
    {
        Handle handle = shader == null ? null : BY_PROGRAM.get(shader);

        if (handle == null || handle.extendedShader.isClosed())
        {
            return false;
        }

        ExtendedShaderAccessor accessor = (ExtendedShaderAccessor) (Object) handle.extendedShader;
        IrisRenderingPipeline parent = accessor.bbs$parent();
        ShaderResourceLayout layout = ((ExtendedShaderVariantAccessor) (Object) handle.variant).bbs$layout();

        if (parent == null || layout == null)
        {
            return false;
        }

        int albedoId = ShaderDrawScope.getShaderTexture(0);
        int unit0Sampler = GL30.glGetIntegeri(GL33.GL_SAMPLER_BINDING, 0);
        GpuTextureView albedoView = IrisTextureBridge.resolveView(albedoId);

        if (albedoView == null)
        {
            albedoView = parent.getWhitePixel().getTextureView();
        }

        Map<String, Object> drawResources = buildDrawResources(albedoView, modelView, dynamicTransforms, layout);
        Map<String, List<GpuBufferSlice>> uniformBuffers = collectUniformBuffers(layout, drawResources);
        int framebuffer = bindRenderTarget(parent, handle);

        RenderSystem.getModelViewStack().pushMatrix();

        try
        {
            RenderSystem.getModelViewStack().set(modelView);
            IrisUtils.updateAlbedo(albedoView);
            updateCapturedState(accessor);
            CommonUniforms.writeDrawUniforms(handle.uniforms);

            accessor.bbs$setDrawResources(drawResources);
            accessor.bbs$setUniformBuffers(uniformBuffers);

            try
            {
                handle.bindings.bind(handle.samplers, handle.uniforms);
            }
            finally
            {
                accessor.bbs$setDrawResources(Map.of());
                accessor.bbs$setUniformBuffers(Map.of());
            }
        }
        finally
        {
            RenderSystem.getModelViewStack().popMatrix();
        }

        /* Use sampler 0 so BBS textures keep their own glTexParameter filtering unless a RenderType explicitly bound a GlSampler. */
        if (handle.albedoUnit >= 0)
        {
            IrisRenderSystem.bindSamplerToUnit(handle.albedoUnit, preserveUnit0Sampler ? unit0Sampler : 0);
        }

        GlState._activeTexture(GL13.GL_TEXTURE0);
        AttachmentState savedAttachments = applyAttachmentState(parent, accessor, handle);
        recordActiveDraw(shader, parent, handle, framebuffer, savedAttachments);

        return true;
    }

    /** Updates Iris's sampler cache and GL sampler binding for the given texture unit. */
    public static void bindSampler(int unit, int sampler)
    {
        if (GlState.isOpenGl())
        {
            IrisRenderSystem.bindSamplerToUnit(unit, sampler);
        }
    }

    /** Rebinds the active Iris draw's albedo unit and PBR companions when a multi-material model swaps textures mid-scope. */
    public static void syncAlbedo(int glId)
    {
        ActiveDraw active = ACTIVE_DRAWS.peek();

        if (active == null || glId <= 0)
        {
            return;
        }

        Handle handle = active.handle;
        GpuTextureView view = IrisTextureBridge.resolveView(glId);

        if (view != null)
        {
            IrisUtils.updateAlbedo(view);
        }

        if (handle.albedoUnit >= 0)
        {
            int previousActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);

            GlState._activeTexture(GL13.GL_TEXTURE0 + handle.albedoUnit);
            GlState._bindTexture(glId);
            IrisRenderSystem.bindSamplerToUnit(handle.albedoUnit, 0);
            GlState._activeTexture(previousActive);
        }

        ExtendedShaderAccessor accessor = (ExtendedShaderAccessor) (Object) handle.extendedShader;
        IrisRenderingPipeline parent = accessor.bbs$parent();

        if (parent != null)
        {
            rebindSamplerUnit(handle.bindings, "normals", parent.normalTextureView());
            rebindSamplerUnit(handle.bindings, "specular", parent.specularTextureView());
        }
    }

    /** Rebinds the albedo texture and its PBR companions onto Iris's assigned units when a layer texture changes mid-scope. */
    public static void rebindAlbedo(GlProgram shader, GpuTextureView view, GpuSampler sampler)
    {
        Handle handle = shader == null ? null : BY_PROGRAM.get(shader);

        if (handle == null || view == null)
        {
            return;
        }

        IrisUtils.updateAlbedo(view);

        if (handle.albedoUnit >= 0 && view.texture() instanceof GlTexture gl)
        {
            int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);

            GlState._activeTexture(GL13.GL_TEXTURE0 + handle.albedoUnit);
            GlState._bindTexture(gl.glId());
            IrisRenderSystem.bindSamplerToUnit(handle.albedoUnit, sampler instanceof GlSampler glSampler ? glSampler.getId() : 0);
            GlState._activeTexture(active);
        }

        ExtendedShaderAccessor accessor = (ExtendedShaderAccessor) (Object) handle.extendedShader;
        IrisRenderingPipeline parent = accessor.bbs$parent();

        if (parent != null)
        {
            rebindSamplerUnit(handle.bindings, "normals", parent.normalTextureView());
            rebindSamplerUnit(handle.bindings, "specular", parent.specularTextureView());
        }
    }

    public static void clearProgram(GlProgram shader)
    {
        ActiveDraw active = ACTIVE_DRAWS.peek();

        if (active == null || active.program != shader)
        {
            return;
        }

        ACTIVE_DRAWS.pop();

        if (active.attachmentState != null)
        {
            restoreAttachmentState(active.attachmentState);
        }

        if (active.framebuffer > 0 && active.defaultDrawBuffers.length > 0)
        {
            IrisRenderSystem.drawBuffers(active.framebuffer, active.defaultDrawBuffers);
        }
    }

    /** Supplies BBS uniform blocks and custom samplers declared in {@code layout} to {@code drawResources} if missing. */
    public static Map<String, Object> supplyBbsUniformBlocks(Map<String, Object> drawResources, ShaderResourceLayout layout)
    {
        List<String> missingBlocks = null;
        List<String> missingSamplers = null;

        for (ShaderResourceLayout.Descriptor descriptor : layout.descriptors())
        {
            String name = descriptor.name();

            if (descriptor.kind() == ShaderResourceLayout.Kind.UNIFORM_BUFFER)
            {
                if (name.startsWith("BBS") && BBSUniforms.getBlock(name) != null
                    && (drawResources == null || !(drawResources.get(name) instanceof GpuBufferSlice)))
                {
                    if (missingBlocks == null)
                    {
                        missingBlocks = new ArrayList<>(4);
                    }

                    missingBlocks.add(name);
                }
            }
            else if (descriptor.kind() == ShaderResourceLayout.Kind.SAMPLER
                && isBbsCustomSampler(name)
                && (drawResources == null || !(drawResources.get(name) instanceof TextureViewAndSampler)))
            {
                if (missingSamplers == null)
                {
                    missingSamplers = new ArrayList<>(3);
                }

                missingSamplers.add(name);
            }
        }

        if (missingBlocks == null && missingSamplers == null)
        {
            return drawResources;
        }

        Map<String, Object> result = drawResources == null ? new HashMap<>() : new HashMap<>(drawResources);

        if (missingBlocks != null)
        {
            BBSUniforms.collectSlices(missingBlocks, result);
        }

        if (missingSamplers != null)
        {
            GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);

            for (String samplerName : missingSamplers)
            {
                TextureHandle handle = resolveBbsSamplerHandle(samplerName);
                GpuSampler fallbackSampler = "bbsMaskTexture".equals(samplerName) ? linear : nearest;

                if (handle != null && handle.textureView() != null && !handle.textureView().isClosed())
                {
                    result.put(samplerName, new TextureViewAndSampler(
                        handle.textureView(),
                        handle.sampler() != null ? handle.sampler() : fallbackSampler
                    ));
                }
                else
                {
                    /* Runs from ExtendedShader.apply, inside a render pass: peek only, never upload here.
                     * GameRendererMixin creates the white pixel at the start of every frame. */
                    Texture fallback = RenderPearlDraw.peekWhitePixel();

                    if (fallback != null && fallback.textureView() != null && !fallback.textureView().isClosed())
                    {
                        result.put(samplerName, new TextureViewAndSampler(fallback.textureView(), nearest));
                    }
                }
            }
        }

        return result;
    }

    private static boolean isBbsCustomSampler(String name)
    {
        return "bbsMaskTexture".equals(name) || "bbsBodyMask".equals(name) || "bbsMask".equals(name);
    }

    private static TextureHandle resolveBbsSamplerHandle(String name)
    {
        return switch (name)
        {
            case "bbsMaskTexture" -> ShaderDrawScope.getMaskTexture();
            case "bbsBodyMask" -> ShaderDrawScope.getBodyMaskTexture();
            case "bbsMask" -> ShaderDrawScope.getGlintMaskTexture();
            default -> null;
        };
    }

    /** Resolves the live {@link GpuTextureView} for a BBS custom sampler, falling back to a 1x1 white pixel. */
    public static GpuTextureView resolveBbsSamplerView(String name)
    {
        TextureHandle handle = resolveBbsSamplerHandle(name);

        if (handle != null && handle.textureView() != null && !handle.textureView().isClosed())
        {
            return handle.textureView();
        }

        Texture fallback = RenderPearlDraw.getWhitePixel();

        return fallback != null && fallback.textureView() != null && !fallback.textureView().isClosed()
            ? fallback.textureView()
            : null;
    }

    /** Resolves the native {@link GpuSampler} for a BBS custom sampler. */
    public static GpuSampler resolveBbsNativeSampler(String name)
    {
        TextureHandle handle = resolveBbsSamplerHandle(name);

        if (handle != null && handle.sampler() != null)
        {
            return handle.sampler();
        }

        FilterMode mode = "bbsMaskTexture".equals(name) ? FilterMode.LINEAR : FilterMode.NEAREST;

        return RenderSystem.getSamplerCache().getClampToEdge(mode);
    }

    private static WorldRenderTargets.Phase selectPhase(Map<WorldRenderTargets.Phase, ExtendedShader.Variant> variants, WorldRenderTargets.Phase preferred)
    {
        if (preferred != null && variants.containsKey(preferred))
        {
            return preferred;
        }

        if (variants.containsKey(WorldRenderTargets.Phase.OPAQUE))
        {
            return WorldRenderTargets.Phase.OPAQUE;
        }

        if (variants.containsKey(WorldRenderTargets.Phase.TRANSLUCENT))
        {
            return WorldRenderTargets.Phase.TRANSLUCENT;
        }

        return variants.keySet().iterator().next();
    }

    private static int findAlbedoUnit(GlShaderBindings bindings)
    {
        Object2IntMap<String> map = ((GlShaderBindingsAccessor) (Object) bindings).bbs$bindings();

        for (String candidate : ALBEDO_SAMPLER_NAMES)
        {
            if (map.containsKey(candidate))
            {
                return map.getInt(candidate);
            }
        }

        return -1;
    }

    private static void rebindSamplerUnit(GlShaderBindings bindings, String name, GpuTextureView view)
    {
        if (view == null || !(view.texture() instanceof GlTexture gl))
        {
            return;
        }

        Object2IntMap<String> map = ((GlShaderBindingsAccessor) (Object) bindings).bbs$bindings();

        if (!map.containsKey(name))
        {
            return;
        }

        int unit = map.getInt(name);
        int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);

        GlState._activeTexture(GL13.GL_TEXTURE0 + unit);
        GlState._bindTexture(gl.glId());
        GlState._activeTexture(active);
    }

    private static Map<String, Object> buildDrawResources(GpuTextureView albedoView, Matrix4f modelView, GpuBufferSlice dynamicTransforms, ShaderResourceLayout layout)
    {
        Minecraft client = Minecraft.getInstance();
        GpuSampler nearestClamp = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        GpuSampler linearClamp = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        Map<String, Object> resources = new HashMap<>();

        resources.put("Sampler0", new TextureViewAndSampler(albedoView, nearestClamp));
        resources.put("Sampler1", new TextureViewAndSampler(client.gameRenderer.overlayTexture().getTextureView(), nearestClamp));
        resources.put("Sampler2", new TextureViewAndSampler(client.gameRenderer.lightmap(), linearClamp));

        putIfPresent(resources, "Projection", RenderSystem.getProjectionMatrixBuffer());
        putIfPresent(resources, "Fog", RenderSystem.getShaderFog());
        putIfPresent(resources, "Lighting", RenderSystem.getShaderLights());

        if (RenderSystem.getGlobalSettingsUniform() != null)
        {
            putIfPresent(resources, "Globals", RenderSystem.getGlobalSettingsUniform().slice());
        }

        GpuBufferSlice transforms = dynamicTransforms != null
            ? dynamicTransforms
            : RenderSystem.getDynamicUniforms().writeTransform(modelView, new Vector4f(ShaderDrawScope.getColor()), new Vector3f(), ShaderDrawScope.getTextureMatrix());

        putIfPresent(resources, "DynamicTransforms", transforms);

        return supplyBbsUniformBlocks(resources, layout);
    }

    private static void putIfPresent(Map<String, Object> map, String key, GpuBufferSlice slice)
    {
        if (slice != null)
        {
            map.put(key, slice);
        }
    }

    private static Map<String, List<GpuBufferSlice>> collectUniformBuffers(ShaderResourceLayout layout, Map<String, Object> drawResources)
    {
        Map<String, List<GpuBufferSlice>> buffers = new LinkedHashMap<>();

        for (ShaderResourceLayout.Descriptor descriptor : layout.descriptors())
        {
            if (descriptor.kind() != ShaderResourceLayout.Kind.UNIFORM_BUFFER)
            {
                continue;
            }

            String name = descriptor.name();

            if ("iris_FrameUniforms".equals(name) || "iris_SodiumPushConstants".equals(name))
            {
                continue;
            }

            String key = name.startsWith("iris_") ? name.substring(5) : name;
            Object value = drawResources.get(key);

            if (value instanceof GpuBufferSlice slice)
            {
                buffers.put(name, List.of(slice));
            }
        }

        return buffers;
    }

    private static void updateCapturedState(ExtendedShaderAccessor accessor)
    {
        AlphaTest alpha = accessor.bbs$alpha();

        if (alpha != null)
        {
            CapturedRenderingState.INSTANCE.setCurrentAlphaTest(alpha.reference());
        }

        BlendModeOverride override = accessor.bbs$blendOverride();
        BlendMode mode;

        if (override != null)
        {
            mode = override.blendMode();
        }
        else if (GL11.glIsEnabled(GL11.GL_BLEND))
        {
            mode = new BlendMode(
                GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB),
                GL11.glGetInteger(GL14.GL_BLEND_DST_RGB),
                GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA),
                GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA)
            );
        }
        else
        {
            mode = null;
        }

        CapturedRenderingState.INSTANCE.setBlendMode(mode);
    }

    private static int bindRenderTarget(IrisRenderingPipeline parent, Handle handle)
    {
        String name = handle.extendedShader.getName();
        WorldRenderTargets targets = parent.getWorldTargets();
        RenderFramebuffer framebuffer = targets.getFramebuffer(handle.phase, name);

        if (framebuffer == null)
        {
            return 0;
        }

        int fbo = GlRenderBackend.getFramebuffer(framebuffer.getColorViews(), framebuffer.getDepthView());
        ColorAttachmentPlan plan = targets.getAttachmentPlan(handle.phase, name);
        ColorAttachmentPlan.Program programPlan = plan == null ? null : plan.program(name);

        GlState._glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);

        if (programPlan != null)
        {
            List<Integer> outputs = programPlan.outputLocations();
            int[] drawBuffers = new int[outputs.size()];

            for (int i = 0; i < outputs.size(); i++)
            {
                drawBuffers[i] = GL30.GL_COLOR_ATTACHMENT0 + outputs.get(i);
            }

            IrisRenderSystem.drawBuffers(fbo, drawBuffers);
        }

        return fbo;
    }

    private static AttachmentState applyAttachmentState(IrisRenderingPipeline parent, ExtendedShaderAccessor accessor, Handle handle)
    {
        String name = handle.extendedShader.getName();
        WorldRenderTargets targets = parent.getWorldTargets();
        RenderFramebuffer framebuffer = targets.getFramebuffer(handle.phase, name);
        ColorAttachmentPlan plan = targets.getAttachmentPlan(handle.phase, name);
        ColorAttachmentPlan.Program programPlan = plan == null ? null : plan.program(name);

        if (framebuffer == null || programPlan == null)
        {
            return null;
        }

        List<Integer> outputs = programPlan.outputLocations();
        int count = outputs.size();

        if (count == 0)
        {
            return null;
        }

        AttachmentState saved = captureAttachmentState(count);
        int baseMask = saved.colorMasks[0];
        BlendMode callerBlend = saved.blendEnabled[0] ? saved.blendModes[0] : null;
        ProgramDirectives directives = accessor.bbs$directives();
        List<BlendMode> remapped = null;

        if (directives != null)
        {
            try
            {
                remapped = programPlan.blends(directives, callerBlend);
            }
            catch (IllegalArgumentException ignored)
            {
                remapped = null;
            }
        }

        List<GpuTextureView> colorViews = framebuffer.getColorViews();
        BitSet written = handle.bindings.source != null ? handle.bindings.source.writtenAttachments() : null;

        for (int i = 0; i < count; i++)
        {
            int loc = outputs.get(i);
            boolean writes = written == null || written.get(i);
            int targetMask = baseMask == 0 || !writes ? 0 : (i == 0 ? baseMask : 15);

            GlState._colorMask(i, targetMask);

            boolean integerFormat = loc >= 0 && loc < colorViews.size()
                && colorViews.get(loc) != null
                && PipelineState.isInteger(colorViews.get(loc).texture().getFormat());
            BlendMode targetBlend;

            if (targetMask == 0 || integerFormat)
            {
                targetBlend = null;
            }
            else if (remapped != null && loc >= 0 && loc < remapped.size())
            {
                targetBlend = remapped.get(loc);
            }
            else
            {
                targetBlend = callerBlend;
            }

            if (targetBlend == null)
            {
                GlState._disableBlend(i);
            }
            else
            {
                GlState._enableBlend(i);
                GlPipelineState.blendFunction(i, targetBlend);
            }
        }

        return saved;
    }

    private static AttachmentState captureAttachmentState(int count)
    {
        int[] masks = new int[count];
        boolean[] enabled = new boolean[count];
        BlendMode[] modes = new BlendMode[count];
        boolean indexedBlend = GlPipelineState.supportsIndexedBlend();

        try (MemoryStack stack = MemoryStack.stackPush())
        {
            ByteBuffer mask = stack.malloc(4);

            for (int i = 0; i < count; i++)
            {
                GL30.glGetBooleani_v(GL11.GL_COLOR_WRITEMASK, i, mask);
                masks[i] = (mask.get(0) != 0 ? 1 : 0)
                    | (mask.get(1) != 0 ? 2 : 0)
                    | (mask.get(2) != 0 ? 4 : 0)
                    | (mask.get(3) != 0 ? 8 : 0);
                enabled[i] = GL30.glIsEnabledi(GL11.GL_BLEND, i);

                if (enabled[i])
                {
                    if (indexedBlend)
                    {
                        modes[i] = new BlendMode(
                            GL30.glGetIntegeri(GL14.GL_BLEND_SRC_RGB, i),
                            GL30.glGetIntegeri(GL14.GL_BLEND_DST_RGB, i),
                            GL30.glGetIntegeri(GL14.GL_BLEND_SRC_ALPHA, i),
                            GL30.glGetIntegeri(GL14.GL_BLEND_DST_ALPHA, i)
                        );
                    }
                    else
                    {
                        modes[i] = new BlendMode(
                            GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB),
                            GL11.glGetInteger(GL14.GL_BLEND_DST_RGB),
                            GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA),
                            GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA)
                        );
                    }
                }
            }
        }

        return new AttachmentState(masks, enabled, modes);
    }

    private static void restoreAttachmentState(AttachmentState state)
    {
        /* Sync GlStateManager's non-indexed blend cache before restoring buffer 0 so later immediate draws see real GL state. */
        GlPipelineState.beforeVanillaPipeline();

        for (int i = 0; i < state.colorMasks.length; i++)
        {
            GlState._colorMask(i, state.colorMasks[i]);

            if (state.blendEnabled[i])
            {
                GlState._enableBlend(i);

                if (state.blendModes[i] != null)
                {
                    if (i == 0)
                    {
                        GlState._blendFuncSeparate(
                            state.blendModes[i].srcRgb(), state.blendModes[i].dstRgb(),
                            state.blendModes[i].srcAlpha(), state.blendModes[i].dstAlpha()
                        );
                    }
                    else
                    {
                        GlPipelineState.blendFunction(i, state.blendModes[i]);
                    }
                }
            }
            else
            {
                GlState._disableBlend(i);
            }
        }
    }

    private static void recordActiveDraw(GlProgram shader, IrisRenderingPipeline parent, Handle handle, int fbo, AttachmentState attachmentState)
    {
        int[] defaultDrawBuffers = new int[0];

        if (fbo > 0)
        {
            ColorAttachmentPlan plan = parent.getWorldTargets().getAttachmentPlan(handle.phase, handle.extendedShader.getName());
            ColorAttachmentPlan.Program programPlan = plan == null ? null : plan.program(handle.extendedShader.getName());

            if (programPlan != null && programPlan.attachmentCount() > 0)
            {
                defaultDrawBuffers = new int[programPlan.attachmentCount()];

                for (int i = 0; i < defaultDrawBuffers.length; i++)
                {
                    defaultDrawBuffers[i] = GL30.GL_COLOR_ATTACHMENT0 + i;
                }
            }
        }

        ACTIVE_DRAWS.push(new ActiveDraw(shader, handle, fbo, defaultDrawBuffers, attachmentState));
    }
}
