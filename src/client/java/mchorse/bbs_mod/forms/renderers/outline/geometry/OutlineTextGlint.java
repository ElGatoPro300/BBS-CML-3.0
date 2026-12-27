package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextGrid.Quad;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The glint of the modifiers over the text of a label, with the glint program of BBS (as a mob or a model has it) instead of the vanilla glint layer. The vanilla layer has no mask of its own:
 * it stays on the letters only because it tests the depth for an equal value to what the text wrote, and the two programs round a vertex differently, so some pixels failed at random. The
 * glint of BBS limits itself to the opaque texels of a texture bound in the slot 1 (here the atlas of the glyphs, read through the same UV the glyphs have), so it can test less or equal, a little
 * pulled toward the viewer, and the glyph quads (made of the quads the renderer drew, see {@link OutlineTextQuads}) are drawn as geometry.
 */
public final class OutlineTextGlint
{
    /** The pull toward the viewer of the glint, as polygon offset: the quads of the glint are the ones of the glyphs, in the same plane. */
    private static final float PULL_SLOPE = 1F;
    private static final float PULL_UNITS = 128F;

    private OutlineTextGlint()
    {}

    /**
     * @param quads  the glyph quads of the text, in pixels of the font
     * @param matrix the one that takes pixels of the font to the space of the draw (the stack of the text)
     * @param root   the stack of the form before the pixels are scaled
     */
    public static void draw(GlintTable table, List<Quad> quads, PoseStack root, Matrix4f matrix, float opacity, int light)
    {
        if (quads.isEmpty())
        {
            return;
        }

        int texture = quads.get(0).texture();

        GlintModelPass.mirroringFormUv(() -> GlintModelPass.render(table, opacity, GlintFamily.ENTITY, null, root, texture, light, (selected, tint, illumination) ->
            glyphs(selected.get(), quads, matrix, tint.r, tint.g, tint.b, illumination, opacity)));
    }

    private static void glyphs(GlProgram program, List<Quad> quads, Matrix4f matrix, float r, float g, float b, int light, float opacity)
    {
        if (program == null)
        {
            return;
        }

        Map<Integer, List<Quad>> byTexture = new LinkedHashMap<>();

        for (Quad quad : quads)
        {
            byTexture.computeIfAbsent(quad.texture(), (key) -> new ArrayList<>()).add(quad);
        }

        OutlineGlState saved = OutlineGlState.capture();

        /* A glyph is seen from both sides; the glint stays on its opaque texels by the coverage of the slot 1, so the depth test only has to keep what is in front of the text out */
        GlStateManager._disableCull();
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(DepthConvention.CLOSER_OR_EQUAL);
        GlStateManager._enablePolygonOffset();
        DepthConvention.polygonOffset(-PULL_SLOPE, -PULL_UNITS);

        try
        {
            for (Map.Entry<Integer, List<Quad>> group : byTexture.entrySet())
            {
                OutlineTextMesh mesh = OutlineTextMesh.of(group.getValue(), matrix);

                ShaderDrawScope.setShaderTexture(1, group.getKey());
                OutlineMobGlint.draw(program, new OutlineMobShells.Scope.Mesh(mesh.positions, mesh.uvs, mesh.normals, new int[mesh.count], null, mesh.count), r, g, b, opacity, light);
            }
        }
        finally
        {
            GlStateManager._disablePolygonOffset();
            GlStateManager._polygonOffset(0F, 0F);
            saved.restore();
        }
    }
}
