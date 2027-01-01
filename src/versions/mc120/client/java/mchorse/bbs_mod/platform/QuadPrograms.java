package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;

import java.util.function.Supplier;

/** The program of a picture that takes the light of the world. */
public final class QuadPrograms
{
    private QuadPrograms()
    {}

    public static Supplier<ShaderInstance> lit()
    {
        return BBSRendering.useIrisWorldEntityShader(true) ? GameRenderer::getRendertypeEntityTranslucentShader : BBSShaders::getModel;
    }
}
