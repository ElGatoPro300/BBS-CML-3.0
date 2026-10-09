package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.BBSRendering;

import net.minecraft.client.render.SkyRendering;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/** The sunrise and celestial bodies share the film's world-space yaw. */
@Mixin(SkyRendering.class)
public class SkyRenderingMixin
{
    @WrapOperation(method = {"renderGlowingSky", "renderCelestialBodies"},
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;push()V", ordinal = 0))
    private void bbs$rotateSky(MatrixStack matrices, Operation<Void> original)
    {
        original.call(matrices);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(BBSRendering.getSunPathRotationDegrees()));
    }
}
