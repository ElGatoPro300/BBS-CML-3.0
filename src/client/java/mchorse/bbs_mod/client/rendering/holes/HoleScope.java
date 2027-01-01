package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.cubic.render.vao.Attributes;
import mchorse.bbs_mod.effects.color.render.SpareTextureUnit;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoleAmounts;

import net.minecraft.client.renderer.CompiledShaderProgram;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Turns the holes on in a program for a draw ({@link HoleSourcePatch}), and puts back what it changed when it closes. */
public final class HoleScope implements AutoCloseable
{
    private static final Map<CompiledShaderProgram, Places> PLACES = new WeakHashMap<>();
    /** The silhouette of the body and the mask of a glint go in the last two, and a program can have all of them. */
    private static final int UNIT = 2;
    private static final int KEPT = -1;

    private final Places places;
    private final int previousSampler;
    private final SpareTextureUnit unit;

    /** Where a program has what it needs, which is asked for in every draw; -1 for what it does not have. */
    private record Places(int program, int sampler, boolean shared, int holes, int amounts, int ends, int rest, int slot)
    {
        private static Places of(int program)
        {
            int own = GL20.glGetUniformLocation(program, HoleSourcePatch.SAMPLER);

            return new Places(
                program, own >= 0 ? own : GL20.glGetUniformLocation(program, HoleSourcePatch.SHARED_SAMPLER), own < 0, GL20.glGetUniformLocation(program, HoleSourcePatch.HOLES),
                GL20.glGetUniformLocation(program, HoleSourcePatch.AMOUNTS), GL20.glGetUniformLocation(program, HoleSourcePatch.ENDS),
                GL20.glGetUniformLocation(program, HoleSourcePatch.REST), GL20.glGetAttribLocation(program, HoleSourcePatch.PLACE)
            );
        }

        private boolean areThere()
        {
            return this.sampler >= 0 && this.holes >= 0;
        }
    }

    private static Places placesOf(CompiledShaderProgram shader)
    {
        Places places = PLACES.get(shader);

        if (places == null || places.program() != shader.getProgramId())
        {
            places = Places.of(shader.getProgramId());
            PLACES.put(shader, places);
        }

        return places;
    }

    /** @return the attribute a program takes the place of a vertex from: one of its own, or the one of the overlay */
    static int slotOf(CompiledShaderProgram shader)
    {
        int slot = placesOf(shader).slot();

        return slot >= 0 ? slot : Attributes.OVERLAY_UV;
    }

    /** @return whether the only texture there is for the holes has the silhouette of the body now */
    static boolean isTaken(CompiledShaderProgram shader)
    {
        return placesOf(shader).shared() && GL20.glGetUniformi(shader.getProgramId(), GL20.glGetUniformLocation(shader.getProgramId(), "bbsUseMask")) != 0;
    }

    /** @return whether the program leaves out what falls on the holes */
    public static boolean supports(CompiledShaderProgram shader)
    {
        return shader != null && placesOf(shader).areThere();
    }

    /**
     * @param shader  one that {@link #supports} it
     * @param texture the picture of the holes
     * @param amounts how many of the blocks are gone, for each group
     * @param rests   the overlay (or the light of a text) of each group, whose place in the vertices is taken
     * @param grouped whether the vertices say which group they are of
     */
    HoleScope(CompiledShaderProgram shader, int texture, List<HoleAmounts> amounts, int[] rests, boolean grouped)
    {
        this.places = placesOf(shader);
        /* The one that is only for the holes can stay as it is left */
        this.previousSampler = this.places.shared() ? GL20.glGetUniformi(this.places.program(), this.places.sampler()) : KEPT;
        this.unit = new SpareTextureUnit(texture, UNIT);
        this.set(this.unit.unit(), amounts, rests, grouped);
    }

    /** @param amounts {@code null} for no holes */
    private void set(int sampler, List<HoleAmounts> amounts, int[] rests, boolean grouped)
    {
        int current = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try
        {
            GL20.glUseProgram(this.places.program());
            if (sampler != KEPT)
            {
                GL20.glUniform1i(this.places.sampler(), sampler);
            }

            GL20.glUniform1i(this.places.holes(), amounts == null ? 0 : grouped ? 2 : 1);

            if (amounts != null)
            {
                this.send(amounts, rests);
            }
        }
        finally
        {
            GL20.glUseProgram(current);
        }
    }

    private void send(List<HoleAmounts> amounts, int[] rests)
    {
        int[] overlays = new int[rests.length * 2];
        float[] gone = new float[rests.length * 4];
        int[] ends = null;

        for (int i = 0; i < rests.length; i++)
        {
            HoleAmounts group = amounts.get(i);

            overlays[i * 2] = rests[i] & 0xFFFF;
            overlays[i * 2 + 1] = rests[i] >> 16 & 0xFFFF;
            gone[i * 4] = group.even();

            if (group.grid() != null)
            {
                ends = ends == null ? new int[HoleSourcePatch.ENDS_WORDS * rests.length] : ends;
                gone[i * 4 + 1] = group.most();
                pack(group.grid(), ends, i * HoleSourcePatch.ENDS_WORDS, gone, i * 4 + 2);
            }
        }

        GL20.glUniform2iv(this.places.rest(), overlays);
        GL20.glUniform4fv(this.places.amounts(), gone);

        if (ends != null)
        {
            GL30.glUniform4uiv(this.places.ends(), ends);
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
        this.set(this.previousSampler, null, null, false);
        this.unit.close();
    }
}
