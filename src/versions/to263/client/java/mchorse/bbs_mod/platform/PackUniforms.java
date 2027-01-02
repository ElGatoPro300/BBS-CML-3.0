package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.graphics.GpuProgram;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/** The values that the mod puts in the programs of a shader pack or of an addon, that the game does not know. */
public final class PackUniforms
{
    private PackUniforms()
    {}

    public static boolean has(GpuProgram program, String name)
    {
        return GL20.glGetUniformLocation(program.bbs$id(), name) >= 0;
    }

    /** Nothing happens when the program has no value with that name. */
    public static void set(GpuProgram program, String name, int value)
    {
        int id = program.bbs$id();
        int location = GL20.glGetUniformLocation(id, name);

        if (location < 0)
        {
            return;
        }

        int previous = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try
        {
            GL20.glUseProgram(id);
            GL20.glUniform1i(location, value);
        }
        finally
        {
            GL20.glUseProgram(previous);
        }
    }

    /** For all the programs that have it, in the versions where they share it. In the others each one takes it when it is bound. */
    public static void share(String name, float value)
    {}

    /** For the program that is bound now, by its number. */
    public static void setBound(int program, String name, float value)
    {
        int location = GL20.glGetUniformLocation(program, name);

        if (location >= 0)
        {
            GL20.glUniform1f(location, value);
        }
    }
}
