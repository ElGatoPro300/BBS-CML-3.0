package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.client.rendering.holes.HoleTexture;
import mchorse.bbs_mod.client.rendering.holes.HoleTextures;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoleAmounts;
import mchorse.bbs_mod.modifiers.geometry.mesh.HolePicture;
import mchorse.bbs_mod.modifiers.geometry.mesh.SkinnedCut;
import mchorse.bbs_mod.modifiers.geometry.mesh.SkinnedHoles;

import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.texture.OverlayTexture;

import org.lwjgl.opengl.GL30;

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

    /** Draws some vertices, with the program and the vertices already bound. */
    void draw(CompiledShaderProgram program, int overlay, int first, int count)
    {
        for (int batch = 0; batch < this.amounts.size(); batch++)
        {
            Holes holes = this.holesOf(batch, overlay);

            holes.begin(program, overlay);

            try
            {
                if (this.amounts.size() == 1)
                {
                    GL30.glDrawArrays(GL30.GL_TRIANGLES, first, count);
                }
                else
                {
                    drawRuns(this.placed.runs().get(batch), first, first + count);
                }
            }
            finally
            {
                holes.finish();
            }
        }
    }

    /** @param runs the first vertex of each one and how many there are, one after another */
    private static void drawRuns(int[] runs, int first, int end)
    {
        int[] firsts = new int[runs.length / 2];
        int[] counts = new int[firsts.length];
        int count = 0;

        for (int i = 0; i < firsts.length; i++)
        {
            int from = Math.max(first, runs[i * 2]);
            int size = Math.min(end, runs[i * 2] + runs[i * 2 + 1]) - from;

            if (size > 0)
            {
                firsts[count] = from;
                counts[count] = size;
                count += 1;
            }
        }

        if (count > 0)
        {
            GL30.glMultiDrawArrays(GL30.GL_TRIANGLES, Arrays.copyOf(firsts, count), Arrays.copyOf(counts, count));
        }
    }
}
