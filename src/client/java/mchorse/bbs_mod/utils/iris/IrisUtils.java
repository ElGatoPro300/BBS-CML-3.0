package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.BbsRenderPipelines;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureManager;
import mchorse.bbs_mod.modifiers.pbr.PbrValues;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.shaders.ShaderMenu;

import net.minecraft.client.renderer.texture.TextureHandle;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.api.v0.IrisApiConfig;
import net.irisshaders.iris.gl.uniform.UniformUpdateFrequency;
import net.irisshaders.iris.pbr.loader.PBRTextureLoaderRegistry;
import net.irisshaders.iris.pbr.texture.PBRAtlasTexture;
import net.irisshaders.iris.pbr.texture.PBRTextureHolder;
import net.irisshaders.iris.pbr.texture.PBRTextureManager;
import net.irisshaders.iris.pipeline.IrisPipelines;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.ShaderRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import net.irisshaders.iris.shaderpack.LanguageMap;
import net.irisshaders.iris.shaderpack.ShaderPack;
import net.irisshaders.iris.shaderpack.option.ProfileSet;
import net.irisshaders.iris.shaderpack.option.menu.OptionMenuBooleanOptionElement;
import net.irisshaders.iris.shaderpack.option.menu.OptionMenuContainer;
import net.irisshaders.iris.shaderpack.option.menu.OptionMenuElement;
import net.irisshaders.iris.shaderpack.option.menu.OptionMenuElementScreen;
import net.irisshaders.iris.shaderpack.option.menu.OptionMenuLinkElement;
import net.irisshaders.iris.shaderpack.option.menu.OptionMenuOptionElement;
import net.irisshaders.iris.shaderpack.option.menu.OptionMenuProfileElement;
import net.irisshaders.iris.shaderpack.option.menu.OptionMenuStringOptionElement;
import net.irisshaders.iris.shaderpack.option.values.OptionValues;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.irisshaders.iris.targets.backed.NativeImageBackedSingleColorTexture;
import net.irisshaders.iris.uniforms.custom.cached.CachedUniform;
import net.irisshaders.iris.uniforms.custom.cached.FloatCachedUniform;
import net.irisshaders.iris.uniforms.custom.cached.IntCachedUniform;
import net.irisshaders.iris.vertices.ImmediateState;
import net.irisshaders.iris.vertices.IrisVertexFormats;
import net.irisshaders.iris.vertices.NormI8;
import net.irisshaders.iris.vertices.NormalHelper;
import net.irisshaders.iris.vertices.views.TriView;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.opengl.GlProgram;

import joptsimple.internal.Strings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

public class IrisUtils
{
    private static Set<Texture> textureSet = new HashSet<>();
    private static final Map<Integer, FramebufferSpecularTexture> FRAMEBUFFER_SPECULARS = new HashMap<>();
    private static final Map<Integer, String> TRACKED_PBR_VARIANTS = new HashMap<>();
    private static IrisPbrConstLoader pbrConstLoader;
    private static ShaderProperties properties;
    private static int offscreenDepth;

    public static void setShaderProperties(ShaderProperties shaderProperties)
    {
        properties = shaderProperties;
    }

    public static List<String> getSliderProperties()
    {
        return properties == null ? Collections.emptyList() : properties.getSliderOptions();
    }

    public static Map<String, String> getShadersRawLanguageMap(String language)
    {
        if (Iris.getCurrentPack().isPresent())
        {
            ShaderPack shaderPack = Iris.getCurrentPack().get();
            LanguageMap languageMap = shaderPack.getLanguageMap();
            Map<String, String> map = new HashMap<>();
            Map<String, String> fallback = languageMap.getTranslations("en_us");
            Map<String, String> target = languageMap.getTranslations(language);

            if (fallback != null)
            {
                map.putAll(fallback);
            }

            if (target != null)
            {
                map.putAll(target);
            }

            return map;
        }

        return Collections.emptyMap();
    }

    public static ShaderMenu buildShaderMenu()
    {
        Optional<ShaderPack> packOptional = Iris.getCurrentPack();

        if (packOptional.isEmpty())
        {
            return null;
        }

        ShaderPack pack = packOptional.get();
        OptionMenuContainer container = pack.getMenuContainer();

        if (container == null || container.mainScreen == null)
        {
            return null;
        }

        Set<String> menuOptions = new HashSet<>();
        ShaderMenu.Screen mainScreen = buildShaderMenuScreen(ShaderMenu.MAIN_SCREEN, container.mainScreen, menuOptions);
        Map<String, ShaderMenu.Screen> subScreens = new LinkedHashMap<>();

        for (Map.Entry<String, OptionMenuElementScreen> entry : container.subScreens.entrySet())
        {
            subScreens.put(entry.getKey(), buildShaderMenuScreen(entry.getKey(), entry.getValue(), menuOptions));
        }

        Set<String> curvableInMenu = new HashSet<>();
        Set<String> curvableNotInMenu = new HashSet<>();

        for (ShaderCurves.ShaderVariable variable : ShaderCurves.getVariables())
        {
            if (menuOptions.contains(variable.name))
            {
                curvableInMenu.add(variable.name);
            }
            else
            {
                curvableNotInMenu.add(variable.name);
            }
        }

        String packName = Iris.getIrisConfig().getShaderPackName().orElse("");

        return new ShaderMenu(packName, mainScreen, subScreens, curvableInMenu, curvableNotInMenu);
    }

    private static ShaderMenu.Screen buildShaderMenuScreen(String id, OptionMenuElementScreen screen, Set<String> menuOptions)
    {
        List<ShaderMenu.Cell> cells = new ArrayList<>();

        for (OptionMenuElement element : screen.elements)
        {
            cells.add(buildShaderMenuCell(element, menuOptions));
        }

        return new ShaderMenu.Screen(id, screen.getColumnCount(), cells);
    }

    private static ShaderMenu.Cell buildShaderMenuCell(OptionMenuElement element, Set<String> menuOptions)
    {
        if (element instanceof OptionMenuLinkElement link)
        {
            return ShaderMenu.Cell.link(link.targetScreenId);
        }

        if (element instanceof OptionMenuProfileElement profile)
        {
            ProfileSet profiles = profile.profiles;
            ProfileSet.ProfileResult result = profiles.scan(profile.options, profile.getPendingOptionValues());
            String name = result.current.map((p) -> p.name).orElse("");

            return ShaderMenu.Cell.profile(name, profiles.size());
        }

        if (element instanceof OptionMenuOptionElement option)
        {
            String optionId = option.optionId;
            boolean curvable = ShaderCurves.getVariable(optionId) != null;
            OptionValues values = option.getAppliedOptionValues();

            menuOptions.add(optionId);

            if (element instanceof OptionMenuBooleanOptionElement)
            {
                boolean current = values.getBooleanValueOrDefault(optionId);

                return ShaderMenu.Cell.option(optionId, option.slider, true, curvable, Boolean.toString(current));
            }

            if (element instanceof OptionMenuStringOptionElement)
            {
                String current = values.getStringValueOrDefault(optionId);

                return ShaderMenu.Cell.option(optionId, option.slider, false, curvable, current);
            }

            return ShaderMenu.Cell.option(optionId, option.slider, false, curvable, "");
        }

        return ShaderMenu.Cell.empty();
    }

    public static Map<String, String> getShadersLanguageMap(String language)
    {
        if (Iris.getCurrentPack().isPresent())
        {
            Map<String, String> map = new HashMap<>();
            ShaderPack shaderPack = Iris.getCurrentPack().get();
            LanguageMap languageMap = shaderPack.getLanguageMap();

            Map<String, String> target = languageMap.getTranslations(language);
            Map<String, String> fallback = languageMap.getTranslations("en_us");
            final String prefix = "option.";

            Map<String, DataPath> pathMap = new HashMap<>();

            collectPaths(pathMap, shaderPack.getMenuContainer(), shaderPack.getMenuContainer().mainScreen, Collections.emptyList());
            fillInPaths(map, fallback, pathMap, prefix);
            fillInPaths(map, target, pathMap, prefix);

            return map;
        }

        return Collections.emptyMap();
    }

    private static void fillInPaths(Map<String, String> map, Map<String, String> language, Map<String, DataPath> pathMap, String prefix)
    {
        if (language == null)
        {
            return;
        }

        for (Map.Entry<String, String> entry : language.entrySet())
        {
            if (entry.getKey().startsWith(prefix))
            {
                String optionId = entry.getKey().substring(prefix.length());
                DataPath path = pathMap.get(optionId);
                String value = entry.getValue();

                if (path != null)
                {
                    List<String> translations = new ArrayList<>();

                    for (int i = 0, c = path.strings.size(); i < c; i++)
                    {
                        String string = path.strings.get(i);

                        if (i == c - 1) translations.add(value);
                        else translations.add(language.getOrDefault("screen." + string, string));
                    }

                    value = Strings.join(translations, " > ");
                }

                map.put(entry.getKey(), value);
            }
        }
    }

    private static void collectPaths(Map<String, DataPath> pathMap, OptionMenuContainer container, OptionMenuElementScreen mainScreen, List<String> prefix)
    {
        for (OptionMenuElement element : mainScreen.elements)
        {
            if (element instanceof OptionMenuOptionElement option)
            {
                ArrayList<String> strings = new ArrayList<>(prefix);

                strings.add(option.optionId);
                pathMap.put(option.optionId, new DataPath(strings));
            }
            else if (element instanceof OptionMenuLinkElement link)
            {
                OptionMenuElementScreen screen = container.subScreens.get(link.targetScreenId);

                if (screen != null)
                {
                    ArrayList<String> strings = new ArrayList<>(prefix);

                    strings.add(link.targetScreenId);
                    collectPaths(pathMap, container, screen, strings);
                }
            }
        }
    }

    public static void setup()
    {
        pbrConstLoader = new IrisPbrConstLoader();

        PBRTextureLoaderRegistry.INSTANCE.register(IrisTextureWrapper.class, new IrisTextureWrapperLoader());
        PBRTextureLoaderRegistry.INSTANCE.register(IrisPbrConstWrapper.class, pbrConstLoader);
        PBRTextureLoaderRegistry.INSTANCE.register(FramebufferSpecularTexture.class, new FramebufferSpecularTexture.Loader());
    }

    /**
     * The PBR companions Iris keeps for a texture of the game: for an atlas (the blocks and the items) a specular and a normal atlas built from the {@code _s} and {@code _n} of the sprites in the
     * resource packs, with the layout of the albedo atlas; for the texture of an entity the {@code _s} and {@code _n} next to it. What Iris gives a texture that has none is a single color texture.
     *
     * @return the GL ids of the specular and of the normal texture (0 for one that is the default), or {@code null} when the texture has no PBR of its own
     */
    public static int[] atlasCompanions(int albedoId)
    {
        GpuTexture gpuTexture = IrisTextureBridge.resolveGpuTexture(albedoId);

        if (gpuTexture == null)
        {
            return null;
        }

        PBRTextureHolder holder = PBRTextureManager.INSTANCE.getOrLoadHolder(gpuTexture);
        TextureHandle specular = holder.specularTexture();
        TextureHandle normal = holder.normalTexture();
        boolean hasSpecular = specular instanceof PBRAtlasTexture || specular != null && !(specular instanceof NativeImageBackedSingleColorTexture);
        boolean hasNormal = normal instanceof PBRAtlasTexture || normal != null && !(normal instanceof NativeImageBackedSingleColorTexture);

        if (!hasSpecular && !hasNormal)
        {
            return null;
        }

        return new int[] {hasSpecular ? ShaderDrawScope.getTextureGlId(specular) : 0, hasNormal ? ShaderDrawScope.getTextureGlId(normal) : 0};
    }

    /** Tells Iris that the color texture of a framebuffer form has a specular companion: the third attachment of its buffer. Once per buffer (the ids do not change). */
    public static void trackFramebufferSpecular(int colorId, int specularId, int normalId)
    {
        FramebufferSpecularTexture texture = new FramebufferSpecularTexture(colorId, specularId, normalId);

        FRAMEBUFFER_SPECULARS.put(colorId, texture);
        IrisTextureBridge.track(colorId, texture);
        /* Iris keeps the holder of a texture once it asked for it: the quad of the buffer may have been drawn before (a fill without the attachments, the first frames, the probe), and then it got the
         * default holder, which it kept, so the pack never read the specular attachment (seen in game: the metal of a form worked in one world and not in another). The holder is made again from the
         * tracker the next time the pack asks */
        IrisTextureBridge.invalidatePbr(colorId);
    }

    /** Says whether the specular attachment of the buffer holds what the last fill wrote (otherwise the pack gets the default specular texture). */
    public static void presentFramebufferSpecular(int colorId, boolean valid)
    {
        FramebufferSpecularTexture texture = FRAMEBUFFER_SPECULARS.get(colorId);

        if (texture != null)
        {
            texture.valid = valid;
        }
    }

    public static void trackTexture(Texture texture)
    {
        TextureManager textures = BBSModClient.getTextures();
        Texture error = textures.getError();

        if (texture != error && !textureSet.contains(texture))
        {
            Link key = CollectionUtils.getKey(textures.textures, texture);

            if (key == null && texture.getParent() != null)
            {
                key = CollectionUtils.getKey(textures.animatedTextures, texture.getParent());
            }

            if (key != null)
            {
                int index = -1;

                if (texture.getParent() != null)
                {
                    index = texture.getParent().textures.indexOf(texture);
                }

                IrisTextureBridge.track(texture.id, new IrisTextureWrapper(key, index));
            }

            textureSet.add(texture);
        }
    }

    public static GlProgram getEntityProgram()
    {
        return getProgram(BbsRenderPipelines.ENTITY_TRANSLUCENT);
    }

    public static GlProgram getProgram(RenderPipeline renderPipeline)
    {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();

        if (pipeline instanceof IrisRenderingPipeline shaders)
        {
            ShaderKey key = IrisPipelines.getPipeline(shaders, renderPipeline);

            return key == null ? null : IrisShaderBridge.resolve(shaders.getShaderMap().getShader(key));
        }

        return null;
    }

    public static boolean setupProgram(GlProgram shader, Matrix4f modelView)
    {
        return IrisShaderBridge.setupProgram(shader, modelView, null);
    }

    public static boolean setupProgram(GlProgram shader, Matrix4f modelView, GpuBufferSlice dynamicTransforms)
    {
        return IrisShaderBridge.setupProgram(shader, modelView, dynamicTransforms, false);
    }

    public static boolean setupProgram(GlProgram shader, Matrix4f modelView, GpuBufferSlice dynamicTransforms, boolean preserveUnit0Sampler)
    {
        return IrisShaderBridge.setupProgram(shader, modelView, dynamicTransforms, preserveUnit0Sampler);
    }

    public static void syncAlbedo(int glId)
    {
        IrisShaderBridge.syncAlbedo(glId);
    }

    public static void bindSampler(int unit, int sampler)
    {
        IrisShaderBridge.bindSampler(unit, sampler);
    }

    public static void rebindAlbedo(GlProgram shader, GpuTextureView albedo, GpuSampler sampler)
    {
        IrisShaderBridge.rebindAlbedo(shader, albedo, sampler);
    }

    /** Raw BBS draws bypass the command encoder that normally selects Iris's PBR companions. */
    public static void updateAlbedo(GpuTextureView albedo)
    {
        if (Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline pipeline)
        {
            /* Untracked textures have no companions; clear the previous material instead of inheriting it. */
            pipeline.onSetAlbedoTex(albedo == null ? pipeline.getWhitePixel().getTextureView() : albedo);
        }
    }

    public static GlProgram getTexturedProgram()
    {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();

        return pipeline instanceof IrisRenderingPipeline shaders ? IrisShaderBridge.resolve(shaders.getShaderMap().getShader(ShaderKey.TEXTURED)) : null;
    }

    public static boolean isIrisProgram(GlProgram shader)
    {
        return IrisShaderBridge.isIrisProgram(shader);
    }

    /** Whether the format is one Iris extends vanilla formats into while a shader pack is active. */
    public static boolean isExtendedVertexFormat(VertexFormat format)
    {
        return format == IrisVertexFormats.ENTITY
            || format == IrisVertexFormats.GLYPH
            || format == IrisVertexFormats.TERRAIN
            || format == IrisVertexFormats.ENTITY_GLINT_SPECIAL
            || format == IrisVertexFormats.CLOUDS;
    }

    /** Runs a pipeline lookup without Iris intercepting or logging missing custom-pipeline overrides. */
    public static <T> T withoutShaderOverride(Supplier<T> supplier)
    {
        boolean previous = ImmediateState.bypass;
        ImmediateState.bypass = true;

        try
        {
            return supplier.get();
        }
        finally
        {
            ImmediateState.bypass = previous;
        }
    }

    /** Reads a pipeline's base vertex format without Iris extending it to {@code IrisVertexFormats.*}. */
    public static <T> T withoutVertexExtension(Supplier<T> supplier)
    {
        boolean previous = ImmediateState.skipExtension.get();
        ImmediateState.skipExtension.set(true);

        try
        {
            return supplier.get();
        }
        finally
        {
            ImmediateState.skipExtension.set(previous);
        }
    }

    /** Whether the active Iris shader pipeline overrides this {@link RenderPipeline} in the current world phase. */
    public static boolean hasShaderOverride(RenderPipeline renderPipeline)
    {
        if (renderPipeline == null)
        {
            return false;
        }

        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();

        return pipeline instanceof IrisRenderingPipeline shaders
            && shaders.shouldOverrideShaders()
            && IrisPipelines.getPipeline(shaders, renderPipeline) != null;
    }

    public static void clearProgram(GlProgram shader)
    {
        IrisShaderBridge.clearProgram(shader);
    }

    public static void trackPbrVariant(Texture variant, Link albedo, PbrValues values)
    {
        if (variant == null || variant.id < 0 || albedo == null || values == null)
        {
            return;
        }

        String snapshot = values.quantizedKey();
        String last = TRACKED_PBR_VARIANTS.put(variant.id, snapshot);

        if (!snapshot.equals(last))
        {
            textureSet.add(variant);
            IrisTextureBridge.track(variant.id, new IrisPbrConstWrapper(albedo, variant.id, values));

            if (last != null)
            {
                IrisTextureBridge.invalidatePbr(variant.id);
                PBRTextureManager.notifyPBRTexturesChanged();
            }
        }
    }

    public static void untrackTexture(Texture texture)
    {
        if (texture != null)
        {
            textureSet.remove(texture);
            TRACKED_PBR_VARIANTS.remove(texture.id);
            IrisTextureBridge.untrack(texture.id);
        }
    }

    public static void clearTrackedTextures()
    {
        textureSet.clear();
        TRACKED_PBR_VARIANTS.clear();
        IrisTextureBridge.clear();

        if (pbrConstLoader != null)
        {
            pbrConstLoader.clearCache();
        }
    }
    /**
     * Whether Iris closes the main pass and reopens its own one for translucent terrain. Since Iris 1.12 it does so only while a shader pack
     * pipeline is active; without one it forwards the pass it was given unchanged.
     */
    public static boolean reopensTranslucentPass()
    {
        return Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline;
    }

    public static boolean isShaderPackEnabled()
    {
        return IrisApi.getInstance().isShaderPackInUse();
    }

    public static void toggleShaders()
    {
        IrisApiConfig config = IrisApi.getInstance().getConfig();

        config.setShadersEnabledAndApply(!config.areShadersEnabled());
    }

    /** Reloads the active shader pack so its sources go through the patches again. */
    public static void reloadShaders()
    {
        try
        {
            if (isShaderPackEnabled())
            {
                Iris.reload();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    public static boolean isShadowPass()
    {
        return IrisApi.getInstance().isRenderingShadowPass();
    }

    public static float[] calculateTangents(float[] v, float[] n, float[] u)
    {
        int min = Math.min(v.length / 9, Math.min(u.length / 6, n.length / 9));
        int max = Math.max(v.length / 9, Math.max(u.length / 6, n.length / 9));

        if (min != max)
        {
            return v;
        }

        return calculateTangents(new float[v.length / 3 * 4], v, n, u);
    }

    public static float[] calculateTangents(float[] t, float[] v, float[] n, float[] u)
    {
        int min = Math.min(v.length / 9, Math.min(u.length / 6, n.length / 9));
        int max = Math.max(v.length / 9, Math.max(u.length / 6, n.length / 9));

        if (min != max)
        {
            return t;
        }

        SuperTriangle triangle = new SuperTriangle();

        for (int i = 0, c = v.length / 9; i < c; i++)
        {
            int ot = i * 12;
            int oi = i * 9;
            int ou = i * 6;
            float x0 = v[oi + 0], y0 = v[oi + 1], z0 = v[oi + 2], u0 = u[ou + 0], v0 = u[ou + 1],
                  x1 = v[oi + 3], y1 = v[oi + 4], z1 = v[oi + 5], u1 = u[ou + 2], v1 = u[ou + 3],
                  x2 = v[oi + 6], y2 = v[oi + 7], z2 = v[oi + 8], u2 = u[ou + 4], v2 = u[ou + 5];

            int t1 = NormalHelper.computeTangent(n[oi + 0], n[oi + 1], n[oi + 2], triangle.set(x0, y0, z0, u0, v0, x1, y1, z1, u1, v1, x2, y2, z2, u2, v2));
            int t2 = NormalHelper.computeTangent(n[oi + 3], n[oi + 4], n[oi + 5], triangle.set(x0, y0, z0, u0, v0, x1, y1, z1, u1, v1, x2, y2, z2, u2, v2));
            int t3 = NormalHelper.computeTangent(n[oi + 6], n[oi + 7], n[oi + 8], triangle.set(x0, y0, z0, u0, v0, x1, y1, z1, u1, v1, x2, y2, z2, u2, v2));

            t[ot + 0] = NormI8.unpackX(t1);
            t[ot + 1] = NormI8.unpackY(t1);
            t[ot + 2] = NormI8.unpackZ(t1);
            t[ot + 3] = NormI8.unpackW(t1);

            t[ot + 4] = NormI8.unpackX(t2);
            t[ot + 5] = NormI8.unpackY(t2);
            t[ot + 6] = NormI8.unpackZ(t2);
            t[ot + 7] = NormI8.unpackW(t2);

            t[ot + 8] = NormI8.unpackX(t3);
            t[ot + 9] = NormI8.unpackY(t3);
            t[ot + 10] = NormI8.unpackZ(t3);
            t[ot + 11] = NormI8.unpackW(t3);
        }

        return t;
    }

    public static void addUniforms(List<CachedUniform> list, Map<String, ShaderCurves.ShaderVariable> variableMap)
    {
        for (ShaderCurves.ShaderVariable value : variableMap.values())
        {
            if (value.realtime)
            {
                continue;
            }

            if (value.integer)
            {
                list.add(new IntCachedUniform(value.uniformName, UniformUpdateFrequency.PER_FRAME, () -> (int) value.getValue()));
            }
            else
            {
                list.add(new FloatCachedUniform(value.uniformName, UniformUpdateFrequency.PER_FRAME, value::getValue));
            }
        }
    }

    public static void setMainBound(boolean bound)
    {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();

        if (pipeline != null)
        {
            pipeline.setIsMainBound(bound);
        }
    }

    public static boolean shouldOverrideShaders()
    {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();

        return pipeline instanceof ShaderRenderingPipeline shaders && shaders.shouldOverrideShaders();
    }

    public static void renderOffscreen(Runnable render)
    {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        boolean override = offscreenDepth == 0 && pipeline instanceof ShaderRenderingPipeline shaders && shaders.shouldOverrideShaders();
        boolean shadow = ShadowRenderer.ACTIVE;

        try
        {
            if (override)
            {
                pipeline.setIsMainBound(false);
            }

            offscreenDepth += 1;
            ShadowRenderer.ACTIVE = false;

            if (!GlState.isOpenGl())
            {
                IrisCustomPass.run(() ->
                {
                    render.run();

                    return null;
                });
            }
            else
            {
                render.run();
            }
        }
        finally
        {
            offscreenDepth -= 1;
            ShadowRenderer.ACTIVE = shadow;

            if (override)
            {
                pipeline.setIsMainBound(true);
            }
        }
    }

    public static boolean isRenderingOffscreen()
    {
        return offscreenDepth > 0;
    }

    public static class SuperTriangle implements TriView
    {
        private float x0;
        private float y0;
        private float z0;
        private float u0;
        private float v0;

        private float x1;
        private float y1;
        private float z1;
        private float u1;
        private float v1;

        private float x2;
        private float y2;
        private float z2;
        private float u2;
        private float v2;

        public SuperTriangle set(float x0, float y0, float z0, float u0, float v0, float x1, float y1, float z1, float u1, float v1, float x2, float y2, float z2, float u2, float v2)
        {
            this.x0 = x0;
            this.y0 = y0;
            this.z0 = z0;
            this.u0 = u0;
            this.v0 = v0;

            this.x1 = x1;
            this.y1 = y1;
            this.z1 = z1;
            this.u1 = u1;
            this.v1 = v1;

            this.x2 = x2;
            this.y2 = y2;
            this.z2 = z2;
            this.u2 = u2;
            this.v2 = v2;

            return this;
        }

        @Override
        public float x(int i)
        {
            return i == 0 ? this.x0 : (i == 1 ? this.x1 : this.x2);
        }

        @Override
        public float y(int i)
        {
            return i == 0 ? this.y0 : (i == 1 ? this.y1 : this.y2);
        }

        @Override
        public float z(int i)
        {
            return i == 0 ? this.z0 : (i == 1 ? this.z1 : this.z2);
        }

        @Override
        public float u(int i)
        {
            return i == 0 ? this.u0 : (i == 1 ? this.u1 : this.u2);
        }

        @Override
        public float v(int i)
        {
            return i == 0 ? this.v0 : (i == 1 ? this.v1 : this.v2);
        }
    }
}
