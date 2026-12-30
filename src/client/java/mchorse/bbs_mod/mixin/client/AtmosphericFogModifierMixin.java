package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Vector3f;
import org.joml.Vector3fc;

@Mixin(AtmosphericFogEnvironment.class)
public class AtmosphericFogModifierMixin
{
    /** At sunset the fog takes the color of the sun as much as the camera looks at it, and each side of a 360° picture looks elsewhere: there would be a line between them. */
    @WrapOperation(method = "getBaseColor", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;forwardVector()Lorg/joml/Vector3fc;"))
    private Vector3fc bbs$samePanoramaFog(Camera camera, Operation<Vector3fc> original)
    {
        return BBSModClient.getVideoRecorder().getPanorama().isRendering() ? new Vector3f() : original.call(camera);
    }
}
