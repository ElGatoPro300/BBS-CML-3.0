package mchorse.bbs_mod.client.rendering.armor;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.util.Identifier;

/**
 * The render layers of armor on a soft form. The vanilla armor layers are
 * cutout without blending, so they ignore alpha; these keep the same programs
 * and textures but blend, and the glint tests depth less-or-equal instead of
 * equal, because a soft armor writes no depth for the glint to match.
 */
public final class SoftArmorLayers
{
    private static RenderLayer glint;

    private SoftArmorLayers()
    {}

    /** The armor surface, both faces. */
    public static RenderLayer base(Identifier texture)
    {
        return RenderLayer.getEntityTranslucent(texture);
    }

    /** The trim shells, which pick the faces they keep by culling. */
    public static RenderLayer trim()
    {
        return RenderLayer.getEntityTranslucentCull(TexturedRenderLayers.ARMOR_TRIMS_ATLAS_TEXTURE);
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
}
