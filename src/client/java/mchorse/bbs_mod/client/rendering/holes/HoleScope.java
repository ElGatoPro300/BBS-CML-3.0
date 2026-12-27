package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.effects.color.render.SpareTextureUnit;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoleAmounts;

import net.minecraft.client.gl.ShaderProgram;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.util.Arrays;
import java.util.Map;
import java.util.WeakHashMap;

/** Turns the holes on in a program for a draw ({@link HoleSourcePatch}), and puts back what it changed when it closes. */
public final class HoleScope implements AutoCloseable
{
    private static final Map<ShaderProgram, Places> PLACES = new WeakHashMap<>();

    private final Places places;
    private final int previousSampler;
    private final SpareTextureUnit unit;

    /** Where a program has what it needs, which is asked for in every draw; -1 for what it does not have. */
    private record Places(int program, int sampler, int holes, int amount, int most, int ends, int rest)
    {
        private static Places of(int program)
        {
            int own = GL20.glGetUniformLocation(program, HoleSourcePatch.SAMPLER);

            return new Places(
                program, own >= 0 ? own : GL20.glGetUniformLocation(program, HoleSourcePatch.SHARED_SAMPLER), GL20.glGetUniformLocation(program, HoleSourcePatch.HOLES),
                GL20.glGetUniformLocation(program, HoleSourcePatch.AMOUNT), GL20.glGetUniformLocation(program, HoleSourcePatch.MOST), GL20.glGetUniformLocation(program, HoleSourcePatch.ENDS),
                GL20.glGetUniformLocation(program, HoleSourcePatch.REST)
            );
        }

        private boolean areThere()
        {
            return this.sampler >= 0 && this.holes >= 0;
        }
    }

    private static Places placesOf(ShaderProgram shader)
    {
        Places places = PLACES.get(shader);

        if (places == null || places.program() != shader.getGlRef())
        {
            places = Places.of(shader.getGlRef());
            PLACES.put(shader, places);
        }

        return places;
    }

    /** @return whether the program leaves out what falls on the holes */
    public static boolean supports(ShaderProgram shader)
    {
        return shader != null && placesOf(shader).areThere();
    }

    /**
     * @param shader  one that {@link #supports} it
     * @param texture the picture of the holes
     * @param amounts how many of the blocks are gone
     * @param rest    the overlay (or the light of a text) of the draw, whose place in the vertices is taken
     */
    HoleScope(ShaderProgram shader, int texture, HoleAmounts amounts, int rest)
    {
        this.places = placesOf(shader);
        this.previousSampler = GL20.glGetUniformi(this.places.program(), this.places.sampler());
        this.unit = new SpareTextureUnit(texture, 0);
        this.set(this.unit.unit(), amounts, rest);
    }

    /** @param amounts {@code null} for no holes */
    private void set(int sampler, HoleAmounts amounts, int rest)
    {
        int current = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try
        {
            GL20.glUseProgram(this.places.program());
            GL20.glUniform1i(this.places.sampler(), sampler);
            GL20.glUniform1i(this.places.holes(), amounts == null ? 0 : amounts.grid() == null ? 1 : 2);

            if (amounts != null)
            {
                GL20.glUniform1f(this.places.amount(), amounts.even());
                GL20.glUniform2i(this.places.rest(), rest & 0xFFFF, rest >> 16 & 0xFFFF);

                if (amounts.grid() != null)
                {
                    GL20.glUniform1f(this.places.most(), amounts.most());
                    GL20.glUniform4fv(this.places.ends(), Arrays.copyOf(amounts.grid(), HoleSourcePatch.ENDS_SIZE * 4));
                }
            }
        }
        finally
        {
            GL20.glUseProgram(current);
        }
    }

    @Override
    public void close()
    {
        this.set(this.previousSampler, null, 0);
        this.unit.close();
    }
}
