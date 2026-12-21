package mchorse.bbs_mod.film.pov.depth;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.FullscreenPass;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.renderpearl.api.pipeline.CompareOp;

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
        GlState._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        GlState._disableScissorTest();
        GlState._enableDepthTest();
        GlState._depthFunc(CompareOp.ALWAYS_PASS);
        GlState._disableBlend();
        GlState._disableCull();
        ShaderDrawScope.setShaderTexture(0, world.texture().id);
        ShaderDrawScope.setShaderTexture(1, replays.texture().id);
        ShaderDrawScope.setShaderTexture(2, scene.texture().id);
        ShaderDrawScope.setShaderTexture(3, hands.texture().id);
        ShaderDrawScope.setShaderTexture(4, observed.texture().id);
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
