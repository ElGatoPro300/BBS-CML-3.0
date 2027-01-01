package mchorse.bbs_mod.effects.glint.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.iris.IrisLayerUnwrapper;
import mchorse.bbs_mod.mixin.client.RenderLayerMultiPhaseAccessor;
import mchorse.bbs_mod.mixin.client.RenderLayerParametersAccessor;
import mchorse.bbs_mod.mixin.client.RenderPhaseTextureInvoker;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.util.Identifier;
import net.minecraft.util.TriState;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The glint as a render layer of its own, for what vanilla draws through vertex consumers (items, armor, the head item).
 * It is the glint layer of vanilla (same program, which a shader pack replaces by its own, same texture, blend and
 * layering) with two differences: its texturing phase takes the matrix, strength and tint from {@link GlintContext},
 * and the depth test is equal, as in vanilla, so the glint only appears where the first draw wrote depth (the transparent texels of a skin write none).
 */
public final class GlintLayers
{
    private static final Map<GlintFamily, RenderLayer> LAYERS = new EnumMap<>(GlintFamily.class);
    private static final Map<GlintFamily, RenderLayer> SOFT_LAYERS = new EnumMap<>(GlintFamily.class);
    private static final Map<List<Object>, RenderLayer> MASKED = new HashMap<>();
    private static boolean masking;

    private GlintLayers()
    {}

    /** @return the glint layer of a family: the item one (scale 8) or the entity one (scale 0.16, used by armor) */
    public static RenderLayer layerOf(GlintFamily family)
    {
        return layerOf(family, false);
    }

    /**
     * @param soft whether what is under the glint wrote no depth (a form that is not fully opaque): the glint then tests
     *             less-or-equal instead of equal, as the soft armor does
     */
    public static RenderLayer layerOf(GlintFamily family, boolean soft)
    {
        return (soft ? SOFT_LAYERS : LAYERS).computeIfAbsent(family, (f) -> build(f, soft));
    }

    /** @return whether a layer is a glint layer of vanilla (or of soft armor), which a glint-only redraw leaves out */
    public static boolean isVanillaGlint(RenderLayer layer)
    {
        return !LAYERS.containsValue(layer) && !SOFT_LAYERS.containsValue(layer) && !MASKED.containsValue(layer) && String.valueOf(layer).toLowerCase().contains("glint");
    }

    /**
     * @return whether a layer is not the geometry of an entity: its shadow, its name tag, the debug lines and the leash,
     *         which the dispatcher of entities draws in the same call and a glint-only redraw leaves out
     */
    public static boolean isNotGeometry(RenderLayer layer)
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

        float strength = RenderSystem.getShaderGlintAlpha();

        RenderSystem.setShaderGlintAlpha(strength * SoftArmorPolicy.glintFactor(Math.max(0F, opacity)));

        try
        {
            draw.run();
        }
        finally
        {
            RenderSystem.setShaderGlintAlpha(strength);
        }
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
    public static RenderLayer maskedLayerOf(GlintFamily family, boolean soft, RenderLayer original)
    {
        Optional<Identifier> texture = textureOf(original);

        if (texture.isEmpty())
        {
            return layerOf(family, soft);
        }

        if (!GlintAlphaMask.supports(GlintAlphaMask.programOf(family)))
        {
            /* Without a pack the program of the glint of vanilla has no mask: a soft item gets the program of BBS that samples the texture of the item as one, with the look of the glint of vanilla */
            if (family == GlintFamily.ITEM && soft && !BBSRendering.isIrisShadersEnabled() && BBSShaders.getSoftArmorGlint() != null)
            {
                return MASKED.computeIfAbsent(List.of(family, soft, texture.get(), "bbs"), (key) -> buildSoftItem(texture.get()));
            }

            return layerOf(family, soft);
        }

        return MASKED.computeIfAbsent(List.of(family, soft, texture.get()), (key) -> build(family, soft, texture.get()));
    }

    /** @return the texture the layer binds, when it is a layer made of phases with one texture */
    public static Optional<Identifier> textureOf(RenderLayer layer)
    {
        /* Iris wraps the layers of the entities: the texture is in the layer the game made */
        if (FabricLoader.getInstance().isModLoaded("iris"))
        {
            layer = IrisLayerUnwrapper.unwrap(layer);
        }

        if (!((Object) layer instanceof RenderLayerMultiPhaseAccessor layers))
        {
            return Optional.empty();
        }

        RenderLayer.MultiPhaseParameters phases = layers.bbs$phases();

        if (phases == null)
        {
            return Optional.empty();
        }

        Object texture = ((RenderLayerParametersAccessor) (Object) phases).bbs$texture();

        return texture instanceof RenderPhaseTextureInvoker invoker ? invoker.bbs$id() : Optional.empty();
    }

    /** The glint of a soft item without a pack: the program of BBS, which only draws where the texture of the item (the second sampler) is not transparent, with the blend and the matrix of the glint of vanilla. */
    private static RenderLayer buildSoftItem(Identifier mask)
    {
        String name = "bbs_enchant_item_soft_mask_" + mask;
        RenderLayer.MultiPhaseParameters parameters = RenderLayer.MultiPhaseParameters.builder()
            .program(new RenderPhase.ShaderProgram(BBSShaders.SOFT_ARMOR_GLINT_KEY))
            .texture(RenderPhase.Textures.create().add(ItemRenderer.ITEM_ENCHANTMENT_GLINT, true, false).add(mask, false, false).build())
            .writeMaskState(RenderPhase.COLOR_MASK)
            .cull(RenderPhase.ENABLE_CULLING)
            .depthTest(RenderPhase.LEQUAL_DEPTH_TEST)
            .transparency(RenderPhase.GLINT_TRANSPARENCY)
            .texturing(new RenderPhase.Texturing(name + "_texturing", () -> GlintContext.begin(GlintFamily.ITEM), GlintContext::end))
            .build(false);

        return RenderLayer.of(name, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS, 1536, parameters);
    }

    private static RenderLayer build(GlintFamily family, boolean soft)
    {
        return build(family, soft, null);
    }

    /** @param mask the texture of the layer this one replaces, whose alpha cuts the glint, or {@code null} */
    private static RenderLayer build(GlintFamily family, boolean soft, Identifier mask)
    {
        boolean item = family == GlintFamily.ITEM;
        String name = (item ? "bbs_enchant_item" : "bbs_enchant_entity") + (soft ? "_soft" : "") + (mask == null ? "" : "_masked_" + mask);
        RenderLayer.MultiPhaseParameters.Builder builder = RenderLayer.MultiPhaseParameters.builder()
            .program(item ? RenderPhase.GLINT_PROGRAM : RenderPhase.ARMOR_ENTITY_GLINT_PROGRAM)
            .texture(new RenderPhase.Texture(item ? ItemRenderer.ITEM_ENCHANTMENT_GLINT : ItemRenderer.ENTITY_ENCHANTMENT_GLINT, TriState.TRUE, false))
            .writeMaskState(RenderPhase.COLOR_MASK)
            /* The layers that replace the ones of a mob (they carry the mask) draw the faces that look at the viewer only: the two faces of a flat limb are in one plane, and the far one showed as a ghost */
            .cull(mask == null ? RenderPhase.DISABLE_CULLING : RenderPhase.ENABLE_CULLING)
            .depthTest(soft ? RenderPhase.LEQUAL_DEPTH_TEST : RenderPhase.EQUAL_DEPTH_TEST)
            .transparency(RenderPhase.GLINT_TRANSPARENCY)
            .texturing(new RenderPhase.Texturing(name + "_texturing", () ->
            {
                GlintContext.begin(family);

                if (mask != null)
                {
                    GlintAlphaMask.begin(family, MinecraftClient.getInstance().getTextureManager().getTexture(mask).getGlId());
                }
            }, () ->
            {
                GlintAlphaMask.end();
                GlintContext.end();
            }));

        if (!item)
        {
            builder.layering(RenderPhase.VIEW_OFFSET_Z_LAYERING);
        }

        return RenderLayer.of(name, VertexFormats.POSITION_TEXTURE, VertexFormat.DrawMode.QUADS, 1536, builder.build(false));
    }
}
