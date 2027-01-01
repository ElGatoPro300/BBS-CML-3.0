package mchorse.bbs_mod.effects.glint.render;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.BbsRenderPipelines;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.PipelineVariants;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.mixin.client.RenderLayerAccessor;
import mchorse.bbs_mod.mixin.client.RenderSetupAccessor;
import mchorse.bbs_mod.mixin.client.RenderSetupTextureAccessor;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;

import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The glint as a render layer of its own, for what vanilla draws through vertex consumers (items, armor, the head item).
 * It is the glint layer of vanilla (same program, which a shader pack replaces by its own, same texture, blend and
 * layering) with two differences: its texturing transform takes the matrix, strength and tint from {@link GlintContext},
 * and the depth test is equal, as in vanilla, so the glint only appears where the first draw wrote depth (the transparent texels of a skin write none).
 */
public final class GlintLayers
{
    private record LayerHook(GlintFamily family, int maskTexture, boolean softItem)
    {}

    private static final Map<GlintFamily, RenderType> LAYERS = new EnumMap<>(GlintFamily.class);
    private static final Map<GlintFamily, RenderType> SOFT_LAYERS = new EnumMap<>(GlintFamily.class);
    private static final Map<List<Object>, RenderType> MASKED = new HashMap<>();
    private static final Map<RenderType, LayerHook> HOOKS = new IdentityHashMap<>();
    private static final Map<Integer, RenderPipeline> PIPELINES = new HashMap<>();
    private static boolean masking;
    /** How much is left of the glint of the game in the draw in progress. */
    private static float fade = 1F;

    private GlintLayers()
    {}

    /** @return the glint layer of a family: the item one (scale 8) or the entity one (scale 0.16, used by armor) */
    public static RenderType layerOf(GlintFamily family)
    {
        return layerOf(family, false);
    }

    /**
     * @param soft whether what is under the glint wrote no depth (a form that is not fully opaque): the glint then tests
     *             less-or-equal instead of equal, as the soft armor does
     */
    public static RenderType layerOf(GlintFamily family, boolean soft)
    {
        return (soft ? SOFT_LAYERS : LAYERS).computeIfAbsent(family, (f) -> build(f, soft, 0));
    }

    /** @return whether a layer is a glint layer of vanilla (or of soft armor), which a glint-only redraw leaves out */
    public static boolean isVanillaGlint(RenderType layer)
    {
        return !HOOKS.containsKey(layer) && String.valueOf(layer).toLowerCase().contains("glint");
    }

    /**
     * @return whether a layer is not the geometry of an entity: its shadow, its name tag, the debug lines and the leash,
     *         which the dispatcher of entities draws in the same call and a glint-only redraw leaves out
     */
    public static boolean isNotGeometry(RenderType layer)
    {
        String name = String.valueOf(layer).toLowerCase();

        if (name.startsWith("rendertype["))
        {
            name = name.substring("rendertype[".length());
        }

        return name.contains("shadow") || name.startsWith("text") || name.startsWith("lines") || name.startsWith("leash") || name.startsWith("debug");
    }

    /**
     * Runs a draw with the glint of the game faded by the opacity of what it covers. The glint is added light and does not read the alpha of the
     * vertices, so without this it stays whole over an item or a mob that fades, and goes out at once at the end.
     */
    public static void fadedBy(float opacity, Runnable draw)
    {
        if (opacity >= 1F)
        {
            draw.run();

            return;
        }

        float previous = fade;

        fade = previous * SoftArmorPolicy.glintFactor(Math.max(0F, opacity));

        try
        {
            draw.run();
        }
        finally
        {
            fade = previous;
        }
    }

    public static boolean isFading()
    {
        return fade < 1F;
    }

    /** @return how much is left of the light that a layer adds, which is all of it unless it is the glint of the game over something that fades */
    public static float getFade(RenderType layer)
    {
        return fade < 1F && isVanillaGlint(layer) ? fade : 1F;
    }

    /**
     * Runs a draw whose glint layers carry the mask by alpha of a shader pack (see {@link #maskedLayerOf}): the glint of a form that replaces each layer of its geometry by the glint layer.
     */
    public static void withMasks(Runnable draw)
    {
        masking = true;

        try
        {
            draw.run();
        }
        finally
        {
            masking = false;
        }
    }

    /** @return whether the draw in progress asks for the masks (see {@link #withMasks}) */
    public static boolean isMasking()
    {
        return masking;
    }

    /**
     * @param original the layer of the geometry that the glint layer replaces: its texture is the mask by alpha of the glint
     * @return the glint layer that opens the mask of the program of the pack with the texture of {@code original}, or the plain glint layer when the program has no mask or the layer has no
     *         texture
     */
    public static RenderType maskedLayerOf(GlintFamily family, boolean soft, RenderType original)
    {
        int texture = ShaderDrawScope.getLayerTextureId(original);

        if (texture <= 0)
        {
            return layerOf(family, soft);
        }

        if (!GlintAlphaMask.supports(GlintAlphaMask.programOf(family)))
        {
            Optional<Identifier> mask = textureOf(original);
            if (family == GlintFamily.ITEM && soft && !BBSRendering.isIrisShadersEnabled() && mask.isPresent())
            {
                return MASKED.computeIfAbsent(List.of(family, soft, texture, "bbs"), (key) -> buildSoftItem(mask.get(), texture));
            }

            return layerOf(family, soft);
        }

        return MASKED.computeIfAbsent(List.of(family, soft, texture), (key) -> build(family, soft, texture));
    }

    public static Optional<Identifier> textureOf(RenderType layer)
    {
        if (layer == null)
        {
            return Optional.empty();
        }
        RenderSetup setup = ((RenderLayerAccessor) layer).bbs$getRenderSetup();
        Object texture = ((RenderSetupAccessor) (Object) setup).bbs$getTextures().get("Sampler0");

        return texture instanceof RenderSetupTextureAccessor accessor ? Optional.ofNullable(accessor.bbs$getLocation()) : Optional.empty();
    }

    public static void beginDraw(RenderType layer)
    {
        LayerHook hook = HOOKS.get(layer);

        if (hook == null)
        {
            return;
        }

        GlintContext.begin(hook.family());

        if (hook.softItem())
        {
            ShaderDrawScope.setShaderTexture(1, hook.maskTexture());
        }
        else if (hook.maskTexture() > 0)
        {
            GlintAlphaMask.begin(hook.family(), hook.maskTexture());
        }
    }

    public static void endDraw(RenderType layer)
    {
        if (!HOOKS.containsKey(layer))
        {
            return;
        }

        GlintAlphaMask.end();
        GlintContext.end();
    }

    private static RenderType buildSoftItem(Identifier mask, int texture)
    {
        RenderPipeline pipeline = BbsRenderPipelines.register(PipelineVariants.copy(BBSShaders.getSoftArmorGlintPipeline(), Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/bbs_soft_item_glint_" + texture))
            .withCull(true).build());
        RenderType layer = RenderType.create("bbs_soft_item_glint_" + texture, RenderSetup.nonOitBuilder(pipeline)
            .withTexture("Sampler0", ItemFeatureRenderer.ENCHANTED_GLINT_ITEM)
            .withTexture("Sampler1", mask)
            .setTextureTransform(new TextureTransform("bbs_soft_item_glint", () -> GlintContext.textureMatrix(GlintFamily.ITEM)))
            .createRenderSetup());
        HOOKS.put(layer, new LayerHook(GlintFamily.ITEM, texture, true));

        return layer;
    }

    private static RenderPipeline glintPipeline(boolean soft, boolean cull)
    {
        int key = (soft ? 1 : 0) | (cull ? 2 : 0);

        return PIPELINES.computeIfAbsent(key, (k) ->
        {
            String suffix = (soft ? "_soft" : "_equal") + (cull ? "_cull" : "_nocull");
            RenderPipeline pipeline = BbsRenderPipelines.register(PipelineVariants.copy(RenderPipelines.GLINT, Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/bbs_glint" + suffix))
                .withCull(cull)
                .withDepthStencilState(new DepthStencilState(soft ? DepthConvention.CLOSER_OR_EQUAL : CompareOp.EQUAL, false))
                .build());

            if (BBSRendering.isIrisLoaded())
            {
                IrisFormPipelines.register(pipeline, RenderPipelines.GLINT, false);
            }

            return pipeline;
        });
    }

    /** @param maskTexture the texture id of the texture of the layer this one replaces, whose alpha cuts the glint, or {@code 0} */
    private static RenderType build(GlintFamily family, boolean soft, int maskTexture)
    {
        boolean item = family == GlintFamily.ITEM;
        String name = (item ? "bbs_enchant_item" : "bbs_enchant_entity") + (soft ? "_soft" : "") + (maskTexture == 0 ? "" : "_masked_" + maskTexture);
        RenderSetup.RenderSetupBuilder builder = RenderSetup.nonOitBuilder(glintPipeline(soft, maskTexture != 0))
            .withTexture("Sampler0", item ? ItemFeatureRenderer.ENCHANTED_GLINT_ITEM : ItemFeatureRenderer.ENCHANTED_GLINT_ARMOR)
            .setTextureTransform(new TextureTransform(name + "_texturing", () -> GlintContext.textureMatrix(family)))
            ;

        if (!item)
        {
            builder.setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING);
        }

        RenderType layer = RenderType.create(name, builder.createRenderSetup());

        HOOKS.put(layer, new LayerHook(family, maskTexture, false));

        return layer;
    }
}
