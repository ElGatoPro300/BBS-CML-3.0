package mchorse.bbs_mod.film.pov.depth;

import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.FullscreenPass;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.GpuUniform;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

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
        GlState.rebindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, target);
        GlState.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        GlState.disableScissor();
        GlState.enableDepthTest();
        GlState.depthFunc(GL11.GL_ALWAYS);
        GlState.depthMask(true);
        BBSRendering.colorMask(false, false, false, false);
        GlState.disableBlend();
        GlState.disableCull();
        GL11.glDisable(GL11.GL_STENCIL_TEST);
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
        GpuProgram shader = BBSPrograms.getPovHandDepth();
        if (shader == null || shader.bbs$id() <= 0)
        {
            return;
        }
        GlState.activeTexture(GL13.GL_TEXTURE0);
        GlState.bindTexture(world.texture().id);
        GlState.activeTexture(GL13.GL_TEXTURE1);
        GlState.bindTexture(replays.texture().id);
        GlState.activeTexture(GL13.GL_TEXTURE2);
        GlState.bindTexture(scene.texture().id);
        GlState.activeTexture(GL13.GL_TEXTURE3);
        GlState.bindTexture(hands.texture().id);
        GlState.activeTexture(GL13.GL_TEXTURE4);
        GlState.bindTexture(observed.texture().id);
        GlState.activeTexture(GL13.GL_TEXTURE0);
        set(GpuUniform.of(shader, "Stage"), stage);
        set(GpuUniform.of(shader, "Mode"), mode);
        set(GpuUniform.of(shader, "PriorHands"), priorHands ? 1 : 0);

        GpuUniform clip = GpuUniform.of(shader, "ClipScale");

        if (clip != null)
        {
            clip.set(iris ? 0.125F : 1F);
        }
        if (layer == null)
        {
            layer = RenderType.create("bbs_pov_hand_depth", RenderSetup.builder(BBSShaders.povHandDepthPipeline).createRenderSetup());
        }
        FullscreenPass.draw(shader);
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
