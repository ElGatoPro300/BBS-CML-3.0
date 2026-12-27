package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.effects.color.render.SpareTextureUnit;

import net.minecraft.client.gl.ShaderProgram;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/** Turns the holes on in a program for a draw ({@link HoleSourcePatch}), and puts back what it changed when it closes. */
public final class HoleScope implements AutoCloseable
{
    private final int program;
    private final int samplerLocation;
    private final int previousSampler;
    private final SpareTextureUnit unit;

    private static int samplerOf(int program)
    {
        int own = GL20.glGetUniformLocation(program, HoleSourcePatch.SAMPLER);

        return own >= 0 ? own : GL20.glGetUniformLocation(program, HoleSourcePatch.SHARED_SAMPLER);
    }

    /** @return whether the program leaves out what falls on the holes */
    public static boolean supports(ShaderProgram shader)
    {
        return shader != null && GL20.glGetUniformLocation(shader.getGlRef(), HoleSourcePatch.HOLES) >= 0 && samplerOf(shader.getGlRef()) >= 0;
    }

    /**
     * @param shader  one that {@link #supports} it
     * @param texture the picture of the noise
     * @param amount  how many of the blocks are gone, 0 to 1
     * @param rest    the overlay (or the light of a text) of the draw, whose place in the vertices is taken
     */
    public HoleScope(ShaderProgram shader, int texture, float amount, int rest)
    {
        this.program = shader.getGlRef();
        this.samplerLocation = samplerOf(this.program);
        this.previousSampler = GL20.glGetUniformi(this.program, this.samplerLocation);
        this.unit = new SpareTextureUnit(texture, 0);
        this.set(this.unit.unit(), 1, amount, rest);
    }

    private void set(int sampler, int holes, float amount, int rest)
    {
        int current = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try
        {
            GL20.glUseProgram(this.program);
            GL20.glUniform1i(this.samplerLocation, sampler);
            GL20.glUniform1i(GL20.glGetUniformLocation(this.program, HoleSourcePatch.HOLES), holes);
            GL20.glUniform1f(GL20.glGetUniformLocation(this.program, HoleSourcePatch.AMOUNT), amount);
            GL20.glUniform2i(GL20.glGetUniformLocation(this.program, HoleSourcePatch.REST), rest & 0xFFFF, rest >> 16 & 0xFFFF);
        }
        finally
        {
            GL20.glUseProgram(current);
        }
    }

    @Override
    public void close()
    {
        this.set(this.previousSampler, 0, 0F, 0);
        this.unit.close();
    }
}
