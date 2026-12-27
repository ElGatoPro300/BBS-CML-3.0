package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextGrid.Quad;
import mchorse.bbs_mod.graphics.ShaderDrawScope;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The silhouette of a text that is not drawn, for the contour of an Outline (Visual): the glyph quads of the text (see {@link OutlineTextQuads}) as a buffer the mask draws, with the atlas of the
 * glyphs for the texels it is cut from. A text whose opacity is nothing draws no layer of the game, so nothing would reach the contour; this is what gives it its shape when the contour has an
 * opacity of its own (the output layer).
 */
public final class OutlineTextContour
{
    private OutlineTextContour()
    {}

    /**
     * @param quads  the glyph quads of the text, in pixels of the font
     * @param matrix the one that takes pixels of the font to the space of the draw (the stack of the text)
     */
    public static void captureBody(List<Quad> quads, Matrix4f matrix)
    {
        Map<Integer, List<Quad>> byTexture = new LinkedHashMap<>();

        for (Quad quad : quads)
        {
            byTexture.computeIfAbsent(quad.texture(), (key) -> new ArrayList<>()).add(quad);
        }

        Matrix4f copy = new Matrix4f(matrix);

        for (Map.Entry<Integer, List<Quad>> group : byTexture.entrySet())
        {
            ModelOutlineRenderer.get().captureLayer(() ->
            {
                ShaderDrawScope.setShaderTexture(0, group.getKey());

                return buffer(group.getValue(), copy);
            });
        }
    }

    private static MeshData buffer(List<Quad> quads, Matrix4f matrix)
    {
        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.ENTITY);
        OutlineTextMesh mesh = OutlineTextMesh.of(quads, matrix);

        for (int i = 0; i < mesh.count; i++)
        {
            builder.addVertex(mesh.positions[i * 3], mesh.positions[i * 3 + 1], mesh.positions[i * 3 + 2])
                .setColor(255, 255, 255, 255)
                .setUv(mesh.uvs[i * 2], mesh.uvs[i * 2 + 1])
                .setOverlay(OutlineImmediateLayers.OVERLAY)
                .setLight(0)
                .setNormal(0F, 0F, 1F);
        }

        return builder.build();
    }
}
