package mchorse.bbs_mod.film.pov.depth;

import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.DrawLook;
import mchorse.bbs_mod.graphics.FullscreenPass;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.GpuUniform;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Stateless depth selection/write tracking/merge, sharing one resource-reloaded shader. */
final class PovHandDepthPass
{
    static void draw(int target, int[] viewport, int stage, int mode, boolean iris, boolean priorHands,
        PovDepthTarget world, PovDepthTarget replays, PovDepthTarget scene, PovDepthTarget hands, PovDepthTarget observed)
    {
        BBSRendering.renderOffscreen(() -> drawScoped(target, viewport, stage, mode, iris, priorHands, world, replays, scene, hands, observed));
    }

    private static void drawScoped(int target, int[] viewport, int stage, int mode, boolean iris, boolean priorHands,
        PovDepthTarget world, PovDepthTarget replays, PovDepthTarget scene, PovDepthTarget hands, PovDepthTarget observed)
    {
        GlState.rebindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, target);
        GlState.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        GlState.disableScissor();
        GlState.enableDepthTest();
        GlState.depthFunc(GL11.GL_ALWAYS);
        GlState.depthMask(true);
        GlState.colorMask(false, false, false, false);
        GlState.disableBlend();
        GlState.disableCull();
        GL11.glDisable(GL11.GL_STENCIL_TEST);
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
        GpuProgram shader = BBSPrograms.getPovHandDepth();
        DrawLook.setTexture(0, world.texture().id);
        DrawLook.setTexture(1, replays.texture().id);
        DrawLook.setTexture(2, scene.texture().id);
        DrawLook.setTexture(3, hands.texture().id);
        DrawLook.setTexture(4, observed.texture().id);
        GpuUniform.of(shader, "Stage").set(stage);
        GpuUniform.of(shader, "Mode").set(mode);
        GpuUniform.of(shader, "ClipScale").set(iris ? 0.125F : 1F);
        GpuUniform.of(shader, "PriorHands").set(priorHands ? 1 : 0);
        FullscreenPass.draw(shader);
    }

    private PovHandDepthPass()
    {}
}
