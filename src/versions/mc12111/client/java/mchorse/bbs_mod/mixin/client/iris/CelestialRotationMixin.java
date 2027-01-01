package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.client.BBSRendering;

import net.irisshaders.iris.uniforms.CelestialUniforms;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

/** The celestial view and world-space culling vector use the same film yaw. */
@Mixin(value = CelestialUniforms.class, remap = false)
public class CelestialRotationMixin
{
    @WrapOperation(method = "getCelestialPosition", at = @At(value = "NEW", target = "(Lorg/joml/Matrix4fc;)Lorg/joml/Matrix4f;"), require = 0)
    private Matrix4f bbs$rotateCelestialView(Matrix4fc source, Operation<Matrix4f> original)
    {
        return original.call(source).rotateY((float) Math.toRadians(BBSRendering.getSunPathRotationDegrees()));
    }

    @Inject(method = "getCelestialPositionInWorldSpace", at = @At("RETURN"), require = 0)
    private void bbs$rotateCelestialWorld(boolean moon, float height, CallbackInfoReturnable<Vector4f> info)
    {
        info.getReturnValue().rotateY((float) Math.toRadians(BBSRendering.getSunPathRotationDegrees()));
    }
}
