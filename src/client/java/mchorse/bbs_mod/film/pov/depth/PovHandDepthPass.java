package mchorse.bbs_mod.film.pov.depth;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.FullscreenPass;

import net.minecraft.client.renderer.CompiledShaderProgram;

import com.mojang.blaze3d.systems.RenderSystem;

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
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, target);
        RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        RenderSystem.disableScissor();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.depthMask(true);
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        GL11.glDisable(GL11.GL_STENCIL_TEST);
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
        CompiledShaderProgram shader = BBSShaders.getPovHandDepth();
        RenderSystem.setShaderTexture(0, world.texture().id);
        RenderSystem.setShaderTexture(1, replays.texture().id);
        RenderSystem.setShaderTexture(2, scene.texture().id);
        RenderSystem.setShaderTexture(3, hands.texture().id);
        RenderSystem.setShaderTexture(4, observed.texture().id);
        shader.getUniform("Stage").set(stage);
        shader.getUniform("Mode").set(mode);
        shader.getUniform("ClipScale").set(iris ? 0.125F : 1F);
        shader.getUniform("PriorHands").set(priorHands ? 1 : 0);
        FullscreenPass.draw(shader);
    }

    private PovHandDepthPass()
    {}
}
