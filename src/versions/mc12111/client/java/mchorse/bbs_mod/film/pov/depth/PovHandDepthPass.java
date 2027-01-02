package mchorse.bbs_mod.film.pov.depth;

import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.FullscreenPass;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.GpuProgram;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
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
        GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        GlStateManager._disableScissorTest();
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL11.GL_ALWAYS);
        GlStateManager._depthMask(true);
        GlStateManager._colorMask(false, false, false, false);
        GlStateManager._disableBlend();
        GlStateManager._disableCull();
        GL11.glDisable(GL11.GL_STENCIL_TEST);
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
        GpuProgram shader = BBSPrograms.getPovHandDepth();
        if (shader == null || shader.bbs$id() <= 0)
        {
            return;
        }
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(world.texture().id);
        GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        GlStateManager._bindTexture(replays.texture().id);
        GlStateManager._activeTexture(GL13.GL_TEXTURE2);
        GlStateManager._bindTexture(scene.texture().id);
        GlStateManager._activeTexture(GL13.GL_TEXTURE3);
        GlStateManager._bindTexture(hands.texture().id);
        GlStateManager._activeTexture(GL13.GL_TEXTURE4);
        GlStateManager._bindTexture(observed.texture().id);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        BBSShaders.withProgram(shader, prog ->
        {
            int programId = prog.bbs$id();
            int loc;
            if ((loc = GL20.glGetUniformLocation(programId, "Stage")) >= 0) GL20.glUniform1i(loc, stage);
            if ((loc = GL20.glGetUniformLocation(programId, "Mode")) >= 0) GL20.glUniform1i(loc, mode);
            if ((loc = GL20.glGetUniformLocation(programId, "ClipScale")) >= 0) GL20.glUniform1f(loc, iris ? 0.125F : 1F);
            if ((loc = GL20.glGetUniformLocation(programId, "PriorHands")) >= 0) GL20.glUniform1i(loc, priorHands ? 1 : 0);
        });
        if (layer == null)
        {
            layer = RenderType.create("bbs_pov_hand_depth", RenderSetup.builder(BBSShaders.povHandDepthPipeline).createRenderSetup());
        }
        FullscreenPass.draw(shader);
    }

    private PovHandDepthPass()
    {}
}
