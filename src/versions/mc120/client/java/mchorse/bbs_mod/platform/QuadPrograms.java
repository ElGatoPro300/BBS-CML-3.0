package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.GpuProgram;

import java.util.function.Supplier;

/** The program of a picture that takes the light of the world. */
public final class QuadPrograms
{
    private QuadPrograms()
    {}

    public static Supplier<GpuProgram> lit()
    {
        return BBSRendering.useIrisWorldEntityShader(true) ? Programs::entityTranslucent : BBSPrograms::getModel;
    }
}
