package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.GpuProgram;

/** The values that the mod puts in the programs of a shader pack or of an addon, that the game does not know. */
public final class PackUniforms
{
    private PackUniforms()
    {}

    public static boolean has(GpuProgram program, String name)
    {
        return BBSShaders.hasUniform(program, name);
    }

    /** All the programs that have it share it: it is also kept for the ones that come after. */
    public static void set(GpuProgram program, String name, int value)
    {
        BBSShaders.uniformInt(name, value);
    }

    /** For all the programs that have it, in the versions where they share it. In the others each one takes it when it is bound. */
    public static void share(String name, float value)
    {
        BBSShaders.uniform(name, value);
    }

    /** For the program that draws now. */
    public static void setBound(int program, String name, float value)
    {
        BBSShaders.uniform(name, value);
    }
}
