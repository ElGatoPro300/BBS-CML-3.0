package mchorse.bbs_mod.client.rendering.armor;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;

import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.TriState;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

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
    private static final Map<ResourceLocation, RenderType> BASE_NO_DEPTH = new HashMap<>();
    private static RenderType trimNoDepth;
    private static final Map<ResourceLocation, RenderType> GLINT = new HashMap<>();
    private static RenderType irisGlint;

    private SoftArmorLayers()
    {}

    /** The armor surface; the faces it keeps are picked by culling, the far ones through reversed winding. */
    public static RenderType base(ResourceLocation texture, boolean depthWrite)
    {
        if (depthWrite)
        {
            return RenderType.itemEntityTranslucentCull(texture);
        }

        return BASE_NO_DEPTH.computeIfAbsent(texture, (id) -> translucent("bbs_soft_armor", RenderStateShard.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL_SHADER, id, RenderStateShard.CULL));
    }

    /** The trim shells, which pick the faces they keep by culling. */
    public static RenderType trim(boolean depthWrite)
    {
        if (depthWrite)
        {
            return RenderType.itemEntityTranslucentCull(Sheets.ARMOR_TRIMS_SHEET);
        }

        if (trimNoDepth == null)
        {
            trimNoDepth = translucent("bbs_soft_armor_trim", RenderStateShard.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL_SHADER, Sheets.ARMOR_TRIMS_SHEET, RenderStateShard.CULL);
        }

        return trimNoDepth;
    }

    /**
     * The enchantment glint, drawn only where the texture of the armor is not transparent. The vanilla glint gets
     * that from a depth test equal to what the armor wrote, which a soft armor (no depth write) cannot offer, so the
     * program of BBS samples the armor texture as a mask. It draws additively and tests depth less-or-equal.
     */
    public static RenderType glint(ResourceLocation armorTexture)
    {
        /* With a shader pack the pack draws the vanilla armor glint program, which the BBS program cannot replace. */
        if (BBSRendering.isIrisShadersEnabled())
        {
            return irisGlint();
        }

        return GLINT.computeIfAbsent(armorTexture, (id) ->
        {
            RenderType.CompositeState parameters = RenderType.CompositeState.builder()
                .setShaderState(new RenderStateShard.ShaderStateShard(BBSShaders.SOFT_ARMOR_GLINT_KEY))
                .setTextureState(RenderStateShard.MultiTextureStateShard.builder().add(ItemRenderer.ENCHANTED_GLINT_ENTITY, true, false).add(id, false, false).build())
                .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                .setCullState(RenderStateShard.NO_CULL)
                .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                .setTransparencyState(RenderStateShard.GLINT_TRANSPARENCY)
                .setTexturingState(RenderStateShard.ENTITY_GLINT_TEXTURING)
                .createCompositeState(false);

            return RenderType.create("bbs_soft_armor_glint", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, parameters);
        });
    }

    /**
     * The armor glint for a shader pack: the vanilla glint program (which the pack replaces by its own) with depth
     * less-or-equal, since a soft armor writes no depth for the vanilla test (equal) to match. It covers the whole cube.
     */
    public static RenderType irisGlint()
    {
        if (irisGlint == null)
        {
            RenderType.CompositeState parameters = RenderType.CompositeState.builder()
                .setShaderState(RenderStateShard.RENDERTYPE_ARMOR_ENTITY_GLINT_SHADER)
                .setTextureState(new RenderStateShard.TextureStateShard(ItemRenderer.ENCHANTED_GLINT_ENTITY, TriState.TRUE, false))
                .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                .setCullState(RenderStateShard.CULL)
                .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                .setTransparencyState(RenderStateShard.GLINT_TRANSPARENCY)
                .setTexturingState(RenderStateShard.ENTITY_GLINT_TEXTURING)
                .setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING)
                .createCompositeState(false);

            irisGlint = RenderType.create("bbs_soft_armor_iris_glint", DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS, 1536, parameters);
        }

        return irisGlint;
    }

    /** The vanilla translucent entity layer with the depth write turned off. */
    private static RenderType translucent(String name, RenderStateShard.ShaderStateShard program, ResourceLocation texture, RenderStateShard.CullStateShard cull)
    {
        RenderType.CompositeState parameters = RenderType.CompositeState.builder()
            .setShaderState(program)
            .setTextureState(new RenderStateShard.TextureStateShard(texture, TriState.FALSE, false))
            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
            .setCullState(cull)
            .setLightmapState(RenderStateShard.LIGHTMAP)
            .setOverlayState(RenderStateShard.OVERLAY)
            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
            .createCompositeState(true);

        return RenderType.create(name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, true, true, parameters);
    }
}
