package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.client.BBSRendering;

import net.irisshaders.iris.shadows.ShadowMatrices;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/** Rotate the shadow coordinate frame inversely to the celestial light. */
@Mixin(value = ShadowMatrices.class, remap = false)
public class ShadowRotationMixin
{
    @Inject(method = "createBaselineModelViewMatrix", at = @At("RETURN"), require = 0)
    private static void bbs$rotateShadowView(PoseStack stack, float angle, float path, float near, float far, CallbackInfo info)
    {
        stack.mulPose(Axis.YP.rotationDegrees(-BBSRendering.getSunPathRotationDegrees()));
    }
}
