package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.controller.PlayCameraController;
import mchorse.bbs_mod.film.pov.PovHandPlayback;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.compat.PovIrisHandPass;
import mchorse.bbs_mod.utils.iris.IrisUtils;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Hand;

import net.irisshaders.iris.pathways.HandRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import org.joml.Matrix4fc;

@Mixin(HandRenderer.class)
public class HandRendererMixin
{
    @Inject(method = "isActive", at = @At("HEAD"), cancellable = true, remap = false)
    private void onIsActive(CallbackInfoReturnable<Boolean> info)
    {
        if (IrisUtils.isRenderingOffscreen())
        {
            info.setReturnValue(false);
        }
    }

    @Inject(method = "canRender", at = @At("HEAD"), cancellable = true, remap = false)
    private void bbs$povCanRender(Camera camera, GameRenderer renderer, CallbackInfoReturnable<Boolean> info)
    {
        PovPlaybackFrame frame = PovPlaybackFrame.current(camera.getLastTickDelta());

        if (frame != null)
        {
            info.setReturnValue(frame.hands() && frame.replay().pov.hand.visible.interpolate(frame.tick(), true));
        }
        else if (BBSModClient.getCameraController().getCurrent() instanceof PlayCameraController)
        {
            info.setReturnValue(false);
        }
    }

    @Inject(method = "isHandTranslucent", at = @At("HEAD"), cancellable = true, remap = false)
    private void bbs$povTranslucency(Hand hand, CallbackInfoReturnable<Boolean> info)
    {
        PovPlaybackFrame frame = PovPlaybackFrame.current(MinecraftClient.getInstance().gameRenderer.getCamera().getLastTickDelta());

        if (frame != null)
        {
            info.setReturnValue(PovIrisHandPass.translucent(PovHandPlayback.sampleItem(frame, hand)));
        }
    }

    @Inject(method = "setupGlState", at = @At("TAIL"), remap = false)
    private void bbs$povMatrices(GameRenderer renderer, Camera camera, Matrix4fc model, float delta, CallbackInfoReturnable<MatrixStack> info)
    {
        if (PovPlaybackFrame.current(delta) != null)
        {
            info.getReturnValue().loadIdentity();
        }
    }
}
