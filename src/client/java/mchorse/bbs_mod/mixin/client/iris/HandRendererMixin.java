package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.controller.PlayCameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.pov.PovHandPlayback;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.compat.PovIrisHandPass;
import mchorse.bbs_mod.film.pov.depth.PovHandDepth;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.InteractionHand;

import net.irisshaders.iris.pathways.HandRenderer;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import org.joml.Matrix4fc;

@Mixin(HandRenderer.class)
public class HandRendererMixin
{
    @WrapMethod(method = {"renderSolid", "renderTranslucent"}, remap = false)
    private void bbs$selectHandDepth(Matrix4fc view, float tickDelta, Camera camera, GameRenderer renderer,
        WorldRenderingPipeline pipeline, Operation<Void> original)
    {
        try (PovHandDepth.Scope scope = PovHandDepth.of(renderer).beginHands(PovPlaybackFrame.current(tickDelta), true))
        {
            original.call(view, tickDelta, camera, renderer, pipeline);
        }
    }

    @Inject(method = "isActive", at = @At("HEAD"), cancellable = true, remap = false)
    private void onIsActive(CallbackInfoReturnable<Boolean> info)
    {
        if (SecondarySceneRenderer.get().isRendering() || BBSRendering.isRenderingOffscreen())
        {
            info.setReturnValue(false);
        }
    }

    @Inject(method = "canRender", at = @At("HEAD"), cancellable = true, remap = false)
    private void bbs$povCanRender(Camera camera, GameRenderer renderer, CallbackInfoReturnable<Boolean> info)
    {
        if (SecondarySceneRenderer.get().isRendering() || BBSRendering.isRenderingOffscreen())
        {
            info.setReturnValue(false);
            return;
        }
        PovPlaybackFrame frame = PovPlaybackFrame.current(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));

        if (frame != null)
        {
            info.setReturnValue(frame.hands() && frame.replay().pov.hand.visible.interpolate(frame.tick(), true));
        }
        else if (BBSModClient.getCameraController().getCurrent() instanceof PlayCameraController)
        {
            info.setReturnValue(false);
        }
    }

    @Inject(method = "isHandTranslucent(Lnet/minecraft/world/InteractionHand;)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void bbs$povTranslucency(InteractionHand hand, CallbackInfoReturnable<Boolean> info)
    {
        PovPlaybackFrame frame = PovPlaybackFrame.current(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));

        if (frame != null)
        {
            info.setReturnValue(PovIrisHandPass.translucent(PovHandPlayback.sampleItem(frame, hand)));
        }
    }

}
