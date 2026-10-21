package mchorse.bbs_mod.client.rendering.armor;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * The render layers of armor on a soft form. The vanilla armor layers are
 * cutout without blending, so they ignore alpha; these keep the same programs
 * and textures but blend. A soft armor writes depth only when the form is
 * nearly opaque, so the other layers come in a variant with the depth write
 * off, and the glint tests depth less-or-equal instead of equal, because a
 * soft armor writes no depth for the glint to match.
 */
public final class SoftArmorLayers
{
    private static final Map<Identifier, RenderLayer> BASE_NO_DEPTH = new HashMap<>();
    private static RenderLayer trimNoDepth;
    private static RenderLayer glint;

    private SoftArmorLayers()
    {}

    /** The armor surface, both faces. */
    public static RenderLayer base(Identifier texture, boolean depthWrite)
    {
        if (depthWrite)
        {
            return RenderLayer.getEntityTranslucent(texture);
        }

        return BASE_NO_DEPTH.computeIfAbsent(texture, (id) -> translucent("bbs_soft_armor", RenderPhase.ENTITY_TRANSLUCENT_PROGRAM, id, RenderPhase.DISABLE_CULLING));
    }

    /** The trim shells, which pick the faces they keep by culling. */
    public static RenderLayer trim(boolean depthWrite)
    {
        if (depthWrite)
        {
            return RenderLayer.getEntityTranslucentCull(TexturedRenderLayers.ARMOR_TRIMS_ATLAS_TEXTURE);
        }

        if (trimNoDepth == null)
        {
            trimNoDepth = translucent("bbs_soft_armor_trim", RenderPhase.ENTITY_TRANSLUCENT_CULL_PROGRAM, TexturedRenderLayers.ARMOR_TRIMS_ATLAS_TEXTURE, RenderPhase.ENABLE_CULLING);
        }

        return trimNoDepth;
    }

    /** Armor glint with the depth test of the soft pass. */
    public static RenderLayer glint()
    {
        if (glint == null)
        {
            RenderLayer.MultiPhaseParameters parameters = RenderLayer.MultiPhaseParameters.builder()
                .program(RenderPhase.ARMOR_ENTITY_GLINT_PROGRAM)
                .texture(new RenderPhase.Texture(ItemRenderer.ENTITY_ENCHANTMENT_GLINT, true, false))
                .writeMaskState(RenderPhase.COLOR_MASK)
                .cull(RenderPhase.DISABLE_CULLING)
                .depthTest(RenderPhase.LEQUAL_DEPTH_TEST)
                .transparency(RenderPhase.GLINT_TRANSPARENCY)
                .texturing(RenderPhase.ENTITY_GLINT_TEXTURING)
                .layering(RenderPhase.VIEW_OFFSET_Z_LAYERING)
                .build(false);

            glint = RenderLayer.of("bbs_soft_armor_glint", VertexFormats.POSITION_TEXTURE, VertexFormat.DrawMode.QUADS, 1536, parameters);
        }

        return glint;
    }

    /** The vanilla translucent entity layer with the depth write turned off. */
    private static RenderLayer translucent(String name, RenderPhase.ShaderProgram program, Identifier texture, RenderPhase.Cull cull)
    {
        RenderLayer.MultiPhaseParameters parameters = RenderLayer.MultiPhaseParameters.builder()
            .program(program)
            .texture(new RenderPhase.Texture(texture, false, false))
            .transparency(RenderPhase.TRANSLUCENT_TRANSPARENCY)
            .cull(cull)
            .lightmap(RenderPhase.ENABLE_LIGHTMAP)
            .overlay(RenderPhase.ENABLE_OVERLAY_COLOR)
            .writeMaskState(RenderPhase.COLOR_MASK)
            .build(true);

        return RenderLayer.of(name, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS, 1536, true, true, parameters);
    }
}
