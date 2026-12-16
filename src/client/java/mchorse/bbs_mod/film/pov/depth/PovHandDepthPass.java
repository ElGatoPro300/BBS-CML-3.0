package mchorse.bbs_mod.film.pov.depth;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.FullscreenPass;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.renderpearl.backend.opengl.GlProgram;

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
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, target);
        GlState._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        GlState._disableScissorTest();
        GlState._enableDepthTest();
        GlState._depthFunc(GL11.GL_ALWAYS);
        GlState._depthMask(true);
        BBSRendering.colorMask(false, false, false, false);
        GlState._disableBlend(0);
        GlState._disableCull();
        GL11.glDisable(GL11.GL_STENCIL_TEST);
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
        GlProgram shader = BBSShaders.getPovHandDepth();
        if (shader == null || shader.getProgramId() <= 0)
        {
            return;
        }
        GlState._activeTexture(GL13.GL_TEXTURE0);
        GlState._bindTexture(world.texture().id);
        GlState._activeTexture(GL13.GL_TEXTURE1);
        GlState._bindTexture(replays.texture().id);
        GlState._activeTexture(GL13.GL_TEXTURE2);
        GlState._bindTexture(scene.texture().id);
        GlState._activeTexture(GL13.GL_TEXTURE3);
        GlState._bindTexture(hands.texture().id);
        GlState._activeTexture(GL13.GL_TEXTURE4);
        GlState._bindTexture(observed.texture().id);
        GlState._activeTexture(GL13.GL_TEXTURE0);
        BBSUniforms.POV_HAND_DEPTH.set("Stage", stage);
        BBSUniforms.POV_HAND_DEPTH.set("Mode", mode);
        BBSUniforms.POV_HAND_DEPTH.set("ClipScale", iris ? 0.125F : 1F);
        BBSUniforms.POV_HAND_DEPTH.set("PriorHands", priorHands ? 1 : 0);
        if (layer == null)
        {
            layer = RenderType.create("bbs_pov_hand_depth", RenderSetup.nonOitBuilder(BBSShaders.povHandDepthPipeline).createRenderSetup());
        }
        FullscreenPass.draw(layer);
    }

    private PovHandDepthPass()
    {}
}
