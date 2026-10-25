package mchorse.bbs_mod.effects.glint.render;

import mchorse.bbs_mod.modifiers.glint.GlintFamily;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.item.ItemRenderer;

import java.util.EnumMap;
import java.util.Map;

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
        return !LAYERS.containsValue(layer) && !SOFT_LAYERS.containsValue(layer) && String.valueOf(layer).toLowerCase().contains("glint");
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

    private static RenderLayer build(GlintFamily family, boolean soft)
    {
        boolean item = family == GlintFamily.ITEM;
        String name = (item ? "bbs_enchant_item" : "bbs_enchant_entity") + (soft ? "_soft" : "");
        RenderLayer.MultiPhaseParameters.Builder builder = RenderLayer.MultiPhaseParameters.builder()
            .program(item ? RenderPhase.GLINT_PROGRAM : RenderPhase.ARMOR_ENTITY_GLINT_PROGRAM)
            .texture(new RenderPhase.Texture(item ? ItemRenderer.ITEM_ENCHANTMENT_GLINT : ItemRenderer.ENTITY_ENCHANTMENT_GLINT, true, false))
            .writeMaskState(RenderPhase.COLOR_MASK)
            .cull(RenderPhase.DISABLE_CULLING)
            .depthTest(soft ? RenderPhase.LEQUAL_DEPTH_TEST : RenderPhase.EQUAL_DEPTH_TEST)
            .transparency(RenderPhase.GLINT_TRANSPARENCY)
            .texturing(new RenderPhase.Texturing(name + "_texturing", () -> GlintContext.begin(family), GlintContext::end));

        if (!item)
        {
            builder.layering(RenderPhase.VIEW_OFFSET_Z_LAYERING);
        }

        return RenderLayer.of(name, VertexFormats.POSITION_TEXTURE, VertexFormat.DrawMode.QUADS, 1536, builder.build(false));
    }
}
