package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.rendering.soft.FadedPrograms;
import mchorse.bbs_mod.graphics.GpuProgram;

import java.util.function.Supplier;

/** The program of a picture that takes the light of the world. */
public final class QuadPrograms
{
    private QuadPrograms()
    {}

    public static Supplier<GpuProgram> lit()
    {
        return Programs::entityTranslucent;
    }

    /** The one of a picture without light. */
    public static Supplier<GpuProgram> plain()
    {
        return FadedPrograms::image;
    }
}
