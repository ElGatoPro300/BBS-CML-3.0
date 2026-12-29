package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.SkinnedHoleDraw;

import java.util.ArrayList;
import java.util.List;

/** The holes of the hull of a skinned model. What goes around a triangle of the mesh loses the same as it, so each vertex is where the one it was made from is on the picture. Render thread only. */
final class OutlineHullHoles
{
    /** Where each vertex of the hull is on the picture of its mesh. */
    private final int[] spots;
    private final List<Run> runs = new ArrayList<>();

    /** Vertices that follow one another and are drawn with the same holes, which are {@code null} for a mesh that loses nothing. */
    private record Run(int first, int end, Holes holes)
    {}

    /**
     * @param meshes   the holes of each mesh of the model, {@code null} for one with none
     * @param counts   how many vertices each one has
     * @param mirrored the triangles of all of them whose corners the hull has the other way around, or {@code null}
     */
    OutlineHullHoles(OutlineHullLayout layout, List<SkinnedHoleDraw> meshes, int[] counts, boolean[] mirrored)
    {
        int[] vertices = new int[layout.count()];
        Holes[] triangles = new Holes[vertices.length / 3];
        int at = 0;

        for (int mesh = 0; mesh < counts.length; mesh++)
        {
            SkinnedHoleDraw draw = meshes.get(mesh);

            if (draw != null)
            {
                System.arraycopy(draw.spots(), 0, vertices, at, counts[mesh]);
                System.arraycopy(draw.holesOfTriangles(), 0, triangles, at / 3, counts[mesh] / 3);
            }

            at += counts[mesh];
        }

        for (int triangle = 0; mirrored != null && triangle < mirrored.length; triangle++)
        {
            if (mirrored[triangle])
            {
                int spot = vertices[triangle * 3 + 1];

                vertices[triangle * 3 + 1] = vertices[triangle * 3 + 2];
                vertices[triangle * 3 + 2] = spot;
            }
        }

        this.spots = new int[layout.total()];

        for (int i = 0; i < this.spots.length; i++)
        {
            this.spots[i] = vertices[layout.vertexOf(i)];
        }

        int first = 0;

        for (int i = 3; i <= this.spots.length; i += 3)
        {
            Holes holes = triangles[layout.triangleOf(first / 3)];

            if (i == this.spots.length || triangles[layout.triangleOf(i / 3)] != holes)
            {
                this.runs.add(new Run(first, i, holes));
                first = i;
            }
        }
    }

    /** Draws a part of the hull, which may go with several holes. */
    void draw(ModelVAO vao, int first, int count, Draw draw)
    {
        try
        {
            for (Run run : this.runs)
            {
                int from = Math.max(first, run.first());
                int end = Math.min(first + count, run.end());

                if (end > from)
                {
                    vao.setHoles(run.holes(), this.spots);
                    draw.run(from, end - from);
                }
            }
        }
        finally
        {
            vao.setHoles(null, null);
        }
    }

    interface Draw
    {
        void run(int first, int count);
    }
}
