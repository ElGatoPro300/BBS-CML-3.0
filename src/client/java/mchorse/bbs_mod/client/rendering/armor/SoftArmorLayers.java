package mchorse.bbs_mod.client.rendering.armor;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.util.Identifier;
import net.minecraft.util.TriState;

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
    private static final Map<Identifier, RenderLayer> GLINT = new HashMap<>();
    private static RenderLayer irisGlint;

    private SoftArmorLayers()
    {}

    /** The armor surface; the faces it keeps are picked by culling, the far ones through reversed winding. */
    public static RenderLayer base(Identifier texture, boolean depthWrite)
    {
        if (depthWrite)
        {
            return RenderLayer.getItemEntityTranslucentCull(texture);
        }

        return BASE_NO_DEPTH.computeIfAbsent(texture, (id) -> translucent("bbs_soft_armor", RenderPhase.ITEM_ENTITY_TRANSLUCENT_CULL_PROGRAM, id, RenderPhase.ENABLE_CULLING));
    }

    /** The trim shells, which pick the faces they keep by culling. */
    public static RenderLayer trim(boolean depthWrite)
    {
        if (depthWrite)
        {
            return RenderLayer.getItemEntityTranslucentCull(TexturedRenderLayers.ARMOR_TRIMS_ATLAS_TEXTURE);
        }

        if (trimNoDepth == null)
        {
            trimNoDepth = translucent("bbs_soft_armor_trim", RenderPhase.ITEM_ENTITY_TRANSLUCENT_CULL_PROGRAM, TexturedRenderLayers.ARMOR_TRIMS_ATLAS_TEXTURE, RenderPhase.ENABLE_CULLING);
        }

        return trimNoDepth;
    }

    /**
     * The enchantment glint, drawn only where the texture of the armor is not transparent. The vanilla glint gets
     * that from a depth test equal to what the armor wrote, which a soft armor (no depth write) cannot offer, so the
     * program of BBS samples the armor texture as a mask. It draws additively and tests depth less-or-equal.
     */
    public static RenderLayer glint(Identifier armorTexture)
    {
        /* With a shader pack the pack draws the vanilla armor glint program, which the BBS program cannot replace. */
        if (BBSRendering.isIrisShadersEnabled())
        {
            return irisGlint();
        }

        return GLINT.computeIfAbsent(armorTexture, (id) ->
        {
            RenderLayer.MultiPhaseParameters parameters = RenderLayer.MultiPhaseParameters.builder()
                .program(new RenderPhase.ShaderProgram(BBSShaders.SOFT_ARMOR_GLINT_KEY))
                .texture(RenderPhase.Textures.create().add(ItemRenderer.ENTITY_ENCHANTMENT_GLINT, true, false).add(id, false, false).build())
                .writeMaskState(RenderPhase.COLOR_MASK)
                .cull(RenderPhase.DISABLE_CULLING)
                .depthTest(RenderPhase.LEQUAL_DEPTH_TEST)
                .transparency(RenderPhase.GLINT_TRANSPARENCY)
                .texturing(RenderPhase.ENTITY_GLINT_TEXTURING)
                .build(false);

            return RenderLayer.of("bbs_soft_armor_glint", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS, 1536, parameters);
        });
    }

    /**
     * The armor glint for a shader pack: the vanilla glint program (which the pack replaces by its own) with depth
     * less-or-equal, since a soft armor writes no depth for the vanilla test (equal) to match. It covers the whole cube.
     */
    public static RenderLayer irisGlint()
    {
        if (irisGlint == null)
        {
            RenderLayer.MultiPhaseParameters parameters = RenderLayer.MultiPhaseParameters.builder()
                .program(RenderPhase.ARMOR_ENTITY_GLINT_PROGRAM)
                .texture(new RenderPhase.Texture(ItemRenderer.ENTITY_ENCHANTMENT_GLINT, TriState.TRUE, false))
                .writeMaskState(RenderPhase.COLOR_MASK)
                .cull(RenderPhase.ENABLE_CULLING)
                .depthTest(RenderPhase.LEQUAL_DEPTH_TEST)
                .transparency(RenderPhase.GLINT_TRANSPARENCY)
                .texturing(RenderPhase.ENTITY_GLINT_TEXTURING)
                .layering(RenderPhase.VIEW_OFFSET_Z_LAYERING)
                .build(false);

            irisGlint = RenderLayer.of("bbs_soft_armor_iris_glint", VertexFormats.POSITION_TEXTURE, VertexFormat.DrawMode.QUADS, 1536, parameters);
        }

        return irisGlint;
    }

    /** The vanilla translucent entity layer with the depth write turned off. */
    private static RenderLayer translucent(String name, RenderPhase.ShaderProgram program, Identifier texture, RenderPhase.Cull cull)
    {
        RenderLayer.MultiPhaseParameters parameters = RenderLayer.MultiPhaseParameters.builder()
            .program(program)
            .texture(new RenderPhase.Texture(texture, TriState.FALSE, false))
            .transparency(RenderPhase.TRANSLUCENT_TRANSPARENCY)
            .cull(cull)
            .lightmap(RenderPhase.ENABLE_LIGHTMAP)
            .overlay(RenderPhase.ENABLE_OVERLAY_COLOR)
            .writeMaskState(RenderPhase.COLOR_MASK)
            .build(true);

        return RenderLayer.of(name, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS, 1536, true, true, parameters);
    }
}
