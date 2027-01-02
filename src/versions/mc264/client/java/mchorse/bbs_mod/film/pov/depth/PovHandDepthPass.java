package mchorse.bbs_mod.film.pov.depth;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.FullscreenPass;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.GpuUniform;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import net.minecraft.client.renderer.rendertype.RenderType;

import org.lwjgl.opengl.GL11;

/** Stateless depth selection/write tracking/merge, sharing one resource-reloaded shader. */
final class PovHandDepthPass
{
    private static RenderType layer;

    static void draw(int target, int[] viewport, int stage, int mode, boolean iris, boolean priorHands,
        PovDepthTarget world, PovDepthTarget replays, PovDepthTarget scene, PovDepthTarget hands, PovDepthTarget observed)
    {
        BBSRendering.renderOffscreen(() -> drawScoped(target, viewport, stage, mode, iris, priorHands, world, replays, scene, hands, observed));
    }

    private static void drawScoped(int target, int[] viewport, int stage, int mode, boolean iris, boolean priorHands,
        PovDepthTarget world, PovDepthTarget replays, PovDepthTarget scene, PovDepthTarget hands, PovDepthTarget observed)
    {
        GlState.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        GlState._disableScissorTest();
        GlState.enableDepthTest();
        GlState.depthFunc(GL11.GL_ALWAYS);
        GlState.disableBlend();
        GlState.disableCull();
        ShaderDrawScope.setShaderTexture(0, world.texture().id);
        ShaderDrawScope.setShaderTexture(1, replays.texture().id);
        ShaderDrawScope.setShaderTexture(2, scene.texture().id);
        ShaderDrawScope.setShaderTexture(3, hands.texture().id);
        ShaderDrawScope.setShaderTexture(4, observed.texture().id);
        BBSUniforms.POV_HAND_DEPTH.set("Stage", stage);
        BBSUniforms.POV_HAND_DEPTH.set("Mode", mode);
        BBSUniforms.POV_HAND_DEPTH.set("ClipScale", iris ? 0.125F : 1F);
        BBSUniforms.POV_HAND_DEPTH.set("PriorHands", priorHands ? 1 : 0);
        FullscreenPass.draw(BBSShaders.povHandDepthPipeline);
    }

    private PovHandDepthPass()
    {}

    private static void set(GpuUniform uniform, int value)
    {
        if (uniform != null)
        {
            uniform.set(value);
        }
    }
}
