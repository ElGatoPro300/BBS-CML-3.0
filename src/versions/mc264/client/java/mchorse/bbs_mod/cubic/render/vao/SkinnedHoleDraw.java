package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.client.rendering.holes.HoleTexture;
import mchorse.bbs_mod.client.rendering.holes.HoleTextures;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoleAmounts;
import mchorse.bbs_mod.modifiers.geometry.mesh.HolePicture;
import mchorse.bbs_mod.modifiers.geometry.mesh.SkinnedCut;
import mchorse.bbs_mod.modifiers.geometry.mesh.SkinnedHoles;

import net.minecraft.client.renderer.texture.OverlayTexture;

import com.mojang.blaze3d.pipeline.RenderPipeline;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/** Draws a skinned mesh with its holes. A program only takes the amounts of some groups at a time, so a mesh with many bones that lose blocks takes several draws. Render thread only. */
public final class SkinnedHoleDraw
{
    private final HoleTexture texture;
    private final SkinnedHoles.Placed placed;
    /** The amounts of the groups of each draw. */
    private final List<List<HoleAmounts>> amounts;

    /** @param cut how the faces of the mesh that is drawn are cut, or {@code null} when they are not */
    public SkinnedHoleDraw(SkinnedHoles.Told told, SkinnedCut cut)
    {
        int groups = told.amounts().size();

        this.texture = HoleTextures.of(told.picture());
        this.placed = told.on(cut);
        /* When as many are gone everywhere, the first ones serve for all */
        this.amounts = this.batches(told.amounts(), told.isEven() ? Math.min(groups, HolePicture.MOST_GROUPS) : groups);
    }

    private List<List<HoleAmounts>> batches(List<HoleAmounts> amounts, int groups)
    {
        HoleAmounts[] all = amounts.subList(0, groups).toArray(HoleAmounts[]::new);
        int count = (groups + HolePicture.MOST_GROUPS - 1) / HolePicture.MOST_GROUPS;

        return IntStream.range(0, count).mapToObj((batch) ->
            List.of(Arrays.copyOfRange(all, batch * HolePicture.MOST_GROUPS, Math.min(groups, (batch + 1) * HolePicture.MOST_GROUPS)))
        ).toList();
    }

    /** Where the vertices are on the picture. */
    public int[] spots()
    {
        return this.placed.spots();
    }

    /** @return the holes each triangle has to be drawn with, for who draws them in another order; the ones of a group of bones are the same object */
    public Holes[] holesOfTriangles()
    {
        Holes[] triangles = new Holes[this.placed.spots().length / 3];

        for (int batch = 0; batch < this.amounts.size(); batch++)
        {
            Holes holes = this.holesOf(batch, OverlayTexture.NO_OVERLAY);

            if (this.amounts.size() == 1)
            {
                Arrays.fill(triangles, holes);

                break;
            }

            int[] runs = this.placed.runs().get(batch);

            for (int i = 0; i < runs.length; i += 2)
            {
                Arrays.fill(triangles, runs[i] / 3, (runs[i] + runs[i + 1]) / 3, holes);
            }
        }

        return triangles;
    }

    private Holes holesOf(int batch, int overlay)
    {
        int[] overlays = new int[this.amounts.get(batch).size()];

        Arrays.fill(overlays, overlay);

        return new Holes(this.texture, this.amounts.get(batch), overlays);
    }

    /** Draws some vertices of the mesh. */
    interface Triangles
    {
        /** @param order the vertices to draw, three for each triangle, or {@code null} for all of the run */
        void draw(int[] order);
    }

    /** Draws a run of vertices, with a pipeline that takes the holes. */
    void draw(RenderPipeline pipeline, int overlay, int first, int count, Triangles triangles)
    {
        for (int batch = 0; batch < this.amounts.size(); batch++)
        {
            int[] order = this.amounts.size() == 1 ? null : orderOf(this.placed.runs().get(batch), first, first + count);

            if (order != null && order.length == 0)
            {
                continue;
            }

            Holes holes = this.holesOf(batch, overlay);

            holes.begin(pipeline, overlay);

            try
            {
                triangles.draw(order);
            }
            finally
            {
                holes.finish();
            }
        }
    }

    /** @param runs the first vertex of each one and how many there are, one after another */
    private static int[] orderOf(int[] runs, int first, int end)
    {
        return IntStream.range(0, runs.length / 2).flatMap((run) -> IntStream.range(Math.max(first, runs[run * 2]), Math.min(end, runs[run * 2] + runs[run * 2 + 1]))).toArray();
    }
}
