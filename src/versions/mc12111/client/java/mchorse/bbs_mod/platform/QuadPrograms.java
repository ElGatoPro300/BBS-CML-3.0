package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.GpuProgram;

import net.minecraft.client.renderer.RenderPipelines;

import java.util.function.Supplier;

/** The program of the lit quads. Here it is the one of the mod: the one of the game turns the light of their back side a second time. */
public final class QuadPrograms
{
    private QuadPrograms()
    {}

    public static Supplier<GpuProgram> lit()
    {
        return BBSRendering.useIrisWorldEntityShader(true) ? BBSRendering::getEntityTranslucentProgram : BBSPrograms::getModel;
    }

    /** The one of a picture without light. */
    public static Supplier<GpuProgram> plain()
    {
        return Programs.lazy(RenderPipelines.GUI_TEXTURED);
    }
}
