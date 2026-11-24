package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextGrid.Quad;
import mchorse.bbs_mod.graphics.ShaderDrawScope;

import org.joml.Matrix4f;
import org.joml.Vector3f;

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
    private static final int[] ORDER = {0, 1, 2, 0, 2, 3};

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
        Vector3f position = new Vector3f();

        for (Quad quad : quads)
        {
            for (int corner : ORDER)
            {
                matrix.transformPosition(position.set(quad.x()[corner], quad.y()[corner], 0F));

                builder.addVertex(position.x, position.y, position.z)
                    .setColor(255, 255, 255, 255)
                    .setUv(quad.u()[corner], quad.v()[corner])
                    .setOverlay(OutlineImmediateLayers.OVERLAY)
                    .setLight(0)
                    .setNormal(0F, 0F, 1F);
            }
        }

        return builder.build();
    }
}
