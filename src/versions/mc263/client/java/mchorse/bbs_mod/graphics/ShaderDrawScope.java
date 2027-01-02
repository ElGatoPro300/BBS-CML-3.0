package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.iris.IrisLayerUnwrapper;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.mixin.client.GlGpuBufferAccessor;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.utils.iris.IrisUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.joml.Vector4fc;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.opengl.GlSampler;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.ShaderType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL32;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Binds the engine's uniform blocks for retained BBS meshes without changing the render target. */
public final class ShaderDrawScope implements AutoCloseable
{
    private static final ThreadLocal<Vector4f> COLOR = ThreadLocal.withInitial(() -> new Vector4f(1F));
    private static final ThreadLocal<Matrix4f> TEXTURE_MATRIX = ThreadLocal.withInitial(Matrix4f::new);

    private final GlProgram shader;
    private final ProgramBindings bindings;
    private final boolean irisProgram;
    private final RenderPassState state = new RenderPassState();
    private final List<Binding> savedBindings = new ArrayList<>();
    private final int uniformBuffer = GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING);
    private final int[] samplers = new int[ProgramBindings.SAMPLERS];

    private record Binding(int slot, int buffer, long offset, long length)
    {}

    /** The modulation of the current scoped draw, shared by retained meshes and vanilla layers. */
    public static Vector4fc getColor()
    {
        return COLOR.get();
    }

    public static float[] getColorArray()
    {
        Vector4f color = COLOR.get();

        return new float[] {color.x, color.y, color.z, color.w};
    }

    public static void setColor(float red, float green, float blue, float alpha)
    {
        if (red == 1F && green == 1F && blue == 1F && alpha == 1F)
        {
            COLOR.remove();
        }
        else
        {
            COLOR.set(new Vector4f(red, green, blue, alpha));
        }
    }

    public static Matrix4f getTextureMatrix()
    {
        return new Matrix4f(TEXTURE_MATRIX.get());
    }

    public static void setTextureMatrix(Matrix4f matrix)
    {
        if (matrix == null)
        {
            TEXTURE_MATRIX.remove();
        }
        else
        {
            TEXTURE_MATRIX.set(new Matrix4f(matrix));
        }
    }

    public static void resetTextureMatrix()
    {
        TEXTURE_MATRIX.remove();
    }

    public static int getShaderTexture(int unit)
    {
        int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);

        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
        int id = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GlStateManager._activeTexture(active);

        return id;
    }

    public static void setShaderTexture(int unit, int textureId)
    {
        int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);

        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
        GlStateManager._bindTexture(textureId);
        GlStateManager._activeTexture(active);

        if (unit == 0)
        {
            BBSRendering.syncIrisAlbedo(textureId);
        }
    }

    public static void setShaderTexture(int unit, Identifier id)
    {
        setShaderTexture(unit, getTextureGlId(id));
    }

    public static int getTextureGlId(AbstractTexture texture)
    {
        return texture != null && texture.getTexture() instanceof GlTexture gl ? gl.glId() : 0;
    }

    public static int getTextureGlId(Identifier id)
    {
        if (id == null)
        {
            return 0;
        }

        return getTextureGlId(Minecraft.getInstance().getTextureManager().getTexture(id));
    }

    public static int getLayerTextureId(RenderType layer)
    {
        PreparedRenderType.Texture texture = getLayerTexture(layer);

        return texture != null && texture.textureView() != null && texture.textureView().texture() instanceof GlTexture gl
            ? gl.glId() : 0;
    }

    static PreparedRenderType.Texture getLayerTexture(RenderType layer)
    {
        if (layer == null)
        {
            return null;
        }

        if (BBSRendering.isIrisLoaded())
        {
            layer = IrisLayerUnwrapper.unwrap(layer);
        }

        for (PreparedRenderType.Texture texture : LayerTextures.of(layer))
        {
            if ("Sampler0".equals(texture.name()))
            {
                return texture;
            }
        }

        return null;
    }

    /**
     * Binds the texture of a layer as the one of the draws of the mod. The game keeps the filter of its textures in samplers,
     * which these draws do not use: without one of its own the texture would be read blurred.
     */
    public static void chooseLayerTexture(RenderType layer)
    {
        PreparedRenderType.Texture texture = getLayerTexture(layer);
        int id = getLayerTextureId(layer);

        if (id <= 0)
        {
            return;
        }

        setShaderTexture(0, id);

        if (texture.sampler() != null)
        {
            int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);

            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, texture.sampler().getMagFilter() == FilterMode.LINEAR ? GL11.GL_LINEAR : GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, texture.sampler().getMinFilter() == FilterMode.LINEAR ? GL11.GL_LINEAR_MIPMAP_LINEAR : GL11.GL_NEAREST_MIPMAP_LINEAR);
            GlStateManager._activeTexture(active);
        }
    }

    /** Applies the layer's filtering after the scope clears inherited sampler bindings. */
    public void bindLayerTexture(RenderType layer)
    {
        PreparedRenderType.Texture texture = getLayerTexture(layer);

        if (texture != null && texture.textureView() != null)
        {
            if (this.irisProgram)
            {
                IrisUtils.rebindAlbedo(this.shader, texture.textureView(), texture.sampler());

                return;
            }

            this.bindTexture(0, texture.textureView());

            if (texture.sampler() instanceof GlSampler sampler)
            {
                GL33.glBindSampler(0, sampler.getId());
            }
        }
    }

    public boolean isIrisProgram()
    {
        return this.irisProgram;
    }

    public static Matrix4f readProjection()
    {
        GpuBufferSlice slice = RenderSystem.getProjectionMatrixBuffer();
        if (slice == null)
        {
            return new Matrix4f();
        }
        /* A readback waits for every queued GPU command, which costs whole frames with shader packs. */
        Matrix4f cached = ProjectionCache.get(slice);
        if (cached != null)
        {
            return cached;
        }
        int previous = GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING);
        try (MemoryStack stack = MemoryStack.stackPush())
        {
            FloatBuffer data = stack.mallocFloat(16);
            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, ((GlGpuBufferAccessor) slice.buffer()).bbs$getId());
            GL15.glGetBufferSubData(GL31.GL_UNIFORM_BUFFER, slice.offset(), data);
            return new Matrix4f(data);
        }
        finally
        {
            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, previous);
        }
    }

    public ShaderDrawScope(GpuProgram shader, Matrix4f modelView)
    {
        this(Programs.vanilla(shader), modelView, true);
    }

    public ShaderDrawScope(GpuProgram shader, Matrix4f modelView, boolean lightingTextures)
    {
        this(Programs.vanilla(shader), modelView, lightingTextures);
    }

    public ShaderDrawScope(GlProgram shader, Matrix4f modelView)
    {
        this(shader, modelView, true);
    }

    public ShaderDrawScope(GlProgram shader, Matrix4f modelView, boolean lightingTextures)
    {
        this(shader, modelView, lightingTextures, new Matrix4f());
    }

    /** @param textureMatrix UV transform of the drawn layer (e.g. scrolling glint), identity otherwise */
    public ShaderDrawScope(GlProgram shader, Matrix4f modelView, boolean lightingTextures, Matrix4f textureMatrix)
    {
        this(shader, modelView, lightingTextures, textureMatrix, false);
    }

    /** @param preserveUnit0Sampler true only when the caller explicitly bound a RenderType GlSampler on unit 0 */
    public ShaderDrawScope(GlProgram shader, Matrix4f modelView, boolean lightingTextures, Matrix4f textureMatrix, boolean preserveUnit0Sampler)
    {
        this.shader = shader;
        this.bindings = ProgramBindings.get(shader);
        GlStateManager._glUseProgram(shader.getProgramId());
        boolean isIris = BBSRendering.isIrisLoaded() && IrisUtils.isIrisProgram(shader);
        Matrix4f effectiveTextureMatrix = new Matrix4f(textureMatrix).mul(TEXTURE_MATRIX.get());
        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms().writeTransform(modelView, new Vector4f(COLOR.get()), new Vector3f(), effectiveTextureMatrix);

        if (!isIris)
        {
            this.bind(shader, "Projection", RenderSystem.getProjectionMatrixBuffer());
            this.bind(shader, "Fog", RenderSystem.getShaderFog());
            this.bind(shader, "Lighting", RenderSystem.getShaderLights());
            if (RenderSystem.getGlobalSettingsUniform() != null)
            {
                this.bind(shader, "Globals", RenderSystem.getGlobalSettingsUniform().slice());
            }
            this.bind(shader, "DynamicTransforms", dynamicTransforms);
        }

        for (int i = 0; i < this.samplers.length; i++)
        {
            this.samplers[i] = GL30.glGetIntegeri(GL33.GL_SAMPLER_BINDING, i);
            if (!isIris)
            {
                BBSRendering.bindSampler(i, 0);
                if (this.bindings.hasSourceNames())
                {
                    int location = GL20.glGetUniformLocation(shader.getProgramId(), "Sampler" + i);

                    if (location >= 0)
                    {
                        GL20.glUniform1i(location, i);
                    }
                }
            }
        }
        if (lightingTextures && !isIris)
        {
            Minecraft client = Minecraft.getInstance();
            /* The own glint program uses this slot for the skin alpha mask, not the vanilla overlay. */
            RenderPipeline pipeline = BBSShaders.pipelineOf(shader);
            if (pipeline == null
                || (pipeline != BBSShaders.enchantGlintPipeline
                    && !Objects.equals(pipeline.getShaders().get(ShaderType.FRAGMENT), BBSShaders.getSoftArmorGlintPipeline().getShaders().get(ShaderType.FRAGMENT))))
            {
                this.bindTexture(this.bindings.sampler(1), client.gameRenderer.overlayTexture().getTextureView());
            }
            this.bindTexture(this.bindings.sampler(2), client.gameRenderer.lightmap());
        }
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        BBSUniforms.MODEL.set("ViewRotationMat", InverseView.get());
        this.irisProgram = isIris && IrisUtils.setupProgram(shader, modelView, dynamicTransforms, preserveUnit0Sampler);
        FramebufferEmission.onProgram(Programs.of(shader));
    }

    private void bindTexture(int unit, GpuTextureView view)
    {
        if (unit >= 0 && view != null && view.texture() instanceof GlTexture texture)
        {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
            GlStateManager._bindTexture(texture.glId());
            GlSampler sampler = (GlSampler) RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            GL33.glBindSampler(unit, sampler.getId());
        }
    }

    /** Moves the scope to another part transform without re-capturing state or re-running Iris program setup. */
    public void updateModelView(Matrix4f modelView)
    {
        int slot = this.bindings.block("DynamicTransforms");

        if (slot >= 0)
        {
            GpuBufferSlice slice = RenderSystem.getDynamicUniforms().writeTransform(modelView, new Vector4f(COLOR.get()), new Vector3f(), new Matrix4f(TEXTURE_MATRIX.get()));
            GL30.glBindBufferRange(GL31.GL_UNIFORM_BUFFER, slot,
                ((GlGpuBufferAccessor) slice.buffer()).bbs$getId(), slice.offset(), slice.length());
        }

        if (this.irisProgram)
        {
            this.updateIrisModelView(modelView);
        }
    }

    /* Iris derives these from the model-view only during program setup; keep them in sync per part. */
    private void updateIrisModelView(Matrix4f modelView)
    {
        int modelViewInverse = GL20.glGetUniformLocation(this.shader.getProgramId(), "iris_ModelViewMatInverse");
        int normalMat = GL20.glGetUniformLocation(this.shader.getProgramId(), "iris_NormalMat");

        if (modelViewInverse < 0 && normalMat < 0)
        {
            return;
        }

        Matrix4f inverse = new Matrix4f(modelView).invert();

        try (MemoryStack stack = MemoryStack.stackPush())
        {
            if (modelViewInverse >= 0)
            {
                GL20.glUniformMatrix4fv(modelViewInverse, false, inverse.get(stack.mallocFloat(16)));
            }

            if (normalMat >= 0)
            {
                GL20.glUniformMatrix3fv(normalMat, false, inverse.transpose3x3(new Matrix3f()).get(stack.mallocFloat(9)));
            }
        }
    }

    private void bind(GlProgram shader, String name, GpuBufferSlice slice)
    {
        if (slice != null)
        {
            int slot = this.bindings.block(name);

            if (slot >= 0)
            {
                this.savedBindings.add(new Binding(slot, GL30.glGetIntegeri(GL31.GL_UNIFORM_BUFFER_BINDING, slot),
                    GL32.glGetInteger64i(GL31.GL_UNIFORM_BUFFER_START, slot), GL32.glGetInteger64i(GL31.GL_UNIFORM_BUFFER_SIZE, slot)));
                GL30.glBindBufferRange(GL31.GL_UNIFORM_BUFFER, slot, ((GlGpuBufferAccessor) slice.buffer()).bbs$getId(), slice.offset(), slice.length());
            }
        }
    }

    /** Binds the BBS uniform blocks; call right before drawing, after setting their values. */
    public void flushUniforms()
    {
        BBSUniforms.bind(this.shader);
    }

    /** Texture unit the program samples {@code SamplerN} from, or -1 when it doesn't use it. */
    public int samplerUnit(int index)
    {
        return this.bindings.sampler(index);
    }

    @Override
    public void close()
    {
        FramebufferEmission.afterDraw();
        if (this.irisProgram)
        {
            IrisUtils.clearProgram(Programs.of(this.shader));
        }
        for (Binding binding : this.savedBindings)
        {
            if (binding.buffer() == 0 || binding.length() == 0)
            {
                GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, binding.slot(), binding.buffer());
            }
            else
            {
                GL30.glBindBufferRange(GL31.GL_UNIFORM_BUFFER, binding.slot(), binding.buffer(), binding.offset(), binding.length());
            }
        }
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, this.uniformBuffer);
        for (int i = 0; i < this.samplers.length; i++)
        {
            BBSRendering.bindSampler(i, this.samplers[i]);
        }
        this.state.close();
    }
}
