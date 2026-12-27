package mchorse.bbs_mod.effects.color.render;

import net.minecraft.client.gl.ShaderProgram;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/**
 * Gives a program of a shader pack the holes of a structure for a draw, so it leaves out the pixels that fall on them (the program was patched for it, see
 * {@link mchorse.bbs_mod.utils.iris.HoleMaskShaderTransformer}). The vertices tell where they are on the mask in the place of the overlay, in sixteenths of a texel. What the scope changes is
 * put back when it closes.
 */
public final class PackHoleMask implements AutoCloseable
{
    /** 1 while there are holes. */
    public static final String UNIFORM = "bbsHoles";
    /** The one of {@link PackBodyMask}, where the program has it: the two never go together, and some packs have hardly a texture left. */
    public static final String SHARED_SAMPLER = "bbsBodyMask";
    public static final String SAMPLER = "bbsHoleMask";

    private final int program;
    private final int samplerLocation;
    private final int previousSampler;
    private final SpareTextureUnit unit;

    private static int samplerOf(int program)
    {
        int own = GL20.glGetUniformLocation(program, SAMPLER);

        return own >= 0 ? own : GL20.glGetUniformLocation(program, SHARED_SAMPLER);
    }

    /** @return whether the program leaves out what falls on the holes */
    public static boolean supports(ShaderProgram shader)
    {
        return shader != null && GL20.glGetUniformLocation(shader.getGlRef(), UNIFORM) >= 0 && samplerOf(shader.getGlRef()) >= 0;
    }

    /** @param shader one that {@link #supports} it */
    public PackHoleMask(ShaderProgram shader, int texture)
    {
        this.program = shader.getGlRef();
        this.samplerLocation = samplerOf(this.program);
        this.previousSampler = GL20.glGetUniformi(this.program, this.samplerLocation);
        this.unit = new SpareTextureUnit(texture, 0);
        this.set(this.unit.unit(), 1);
    }

    private void set(int sampler, int holes)
    {
        int current = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try
        {
            GL20.glUseProgram(this.program);
            GL20.glUniform1i(this.samplerLocation, sampler);
            GL20.glUniform1i(GL20.glGetUniformLocation(this.program, UNIFORM), holes);
        }
        finally
        {
            GL20.glUseProgram(current);
        }
    }

    @Override
    public void close()
    {
        this.set(this.previousSampler, 0);
        this.unit.close();
    }
}
