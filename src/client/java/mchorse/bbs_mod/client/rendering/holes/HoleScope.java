package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoleAmounts;

import com.mojang.renderpearl.api.textures.GpuTextureView;

import java.util.List;

/** Gives the holes to the draws that are made until it is closed, whatever they are made with: the ones whose program takes them leave out what falls on the holes. Render thread only. */
public final class HoleScope implements AutoCloseable
{
    private static HoleScope current;

    private final HoleScope previous = current;
    private final HoleTexture texture;
    private final List<HoleAmounts> amounts;
    private final int[] rests;
    private final boolean grouped;

    /** @return the picture of the holes there are now, or {@code null} for none */
    public static GpuTextureView picture()
    {
        return current == null ? null : current.texture.view();
    }

    /**
     * @param texture the picture of the holes
     * @param amounts how many of the blocks are gone, for each group
     * @param rests   the overlay (or the light of a text) of each group, whose place in the vertices is taken
     * @param grouped whether the vertices say which group they are of
     */
    HoleScope(HoleTexture texture, List<HoleAmounts> amounts, int[] rests, boolean grouped)
    {
        this.texture = texture;
        this.amounts = amounts;
        this.rests = rests;
        this.grouped = grouped;
        current = this;
        this.send();
    }

    /** Whether the draws have these now, and not the ones of another that came later. */
    boolean isCurrent()
    {
        return current == this;
    }

    private void send()
    {
        int[] ends = null;

        for (int i = 0; i < this.rests.length; i++)
        {
            HoleAmounts group = this.amounts.get(i);
            float[] gone = {group.even(), 0F, 0F, 0F};

            if (group.grid() != null)
            {
                ends = ends == null ? new int[HoleSourcePatch.ENDS_WORDS * this.rests.length] : ends;
                gone[1] = group.most();
                pack(group.grid(), ends, i * HoleSourcePatch.ENDS_WORDS, gone, 2);
            }

            BBSUniforms.HOLES.setVecAt(HoleSourcePatch.AMOUNTS, i, gone);
        }

        int[] overlays = new int[this.rests.length * 4];

        for (int i = 0; i < this.rests.length; i++)
        {
            overlays[i * 4] = this.rests[i] & 0xFFFF;
            overlays[i * 4 + 1] = this.rests[i] >> 16 & 0xFFFF;
        }

        BBSUniforms.HOLES.setInts(HoleSourcePatch.REST, overlays);
        BBSUniforms.HOLES.set(HoleSourcePatch.HOLES, this.grouped ? 2 : 1);

        if (ends != null)
        {
            BBSUniforms.HOLES.setInts(HoleSourcePatch.ENDS, ends);
        }
    }

    /**
     * Writes a number in each byte, from the least of them to the most. When they are far from each other they change fast, so what is lost is never more than a small part of a block.
     *
     * @param range gets the least, and how much further the most is
     */
    private static void pack(float[] grid, int[] ends, int at, float[] range, int rangeAt)
    {
        float least = Float.MAX_VALUE;
        float most = -Float.MAX_VALUE;

        for (float value : grid)
        {
            least = Math.min(least, value);
            most = Math.max(most, value);
        }

        range[rangeAt] = least;
        range[rangeAt + 1] = most - least;

        for (int i = 0; i < grid.length; i++)
        {
            int part = most > least ? Math.round((grid[i] - least) / (most - least) * 255F) : 0;

            ends[at + i / 4] |= part << i % 4 * 8;
        }
    }

    @Override
    public void close()
    {
        if (current != this)
        {
            return;
        }

        current = this.previous;

        if (current == null)
        {
            BBSUniforms.HOLES.set(HoleSourcePatch.HOLES, 0);
        }
        else
        {
            current.send();
        }
    }
}
