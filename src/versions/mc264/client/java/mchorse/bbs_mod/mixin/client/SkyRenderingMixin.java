package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.BBSRendering;

import net.minecraft.client.renderer.SkyRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/**
 * The sunrise and celestial bodies share the film's world-space yaw.
 */
@Mixin(SkyRenderer.class)
public class SkyRenderingMixin
{
    /** With the chroma sky a shader pack draws its sky alone. */
    @Inject(method = {"renderSunriseAndSunset", "renderSunMoonAndStars"}, at = @At("HEAD"), cancellable = true)
    private void bbs$hideBodies(CallbackInfo info)
    {
        if (BBSRendering.isChromaSkyEnabled())
        {
            info.cancel();
        }
    }

    @WrapOperation(method = {"renderSunriseAndSunset", "renderSunMoonAndStars"},
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0))
    private void bbs$rotateSky(PoseStack matrices, Operation<Void> original)
    {
        original.call(matrices);
        matrices.mulPose(Axis.YP.rotationDegrees(BBSRendering.getSunPathRotationDegrees()));
    }
}
