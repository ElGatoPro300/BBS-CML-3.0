package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovFog;

import net.minecraft.client.renderer.fog.FogRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Vector4f;

import java.nio.ByteBuffer;

/** The recorded blindness and darkness. It is applied before {@link SkyFogMixin}, so it is inside of it and has the last word. */
@Mixin(value = FogRenderer.class, priority = 800)
public abstract class PovFogDistanceMixin
{
    @WrapOperation(method = "setupFog(Lnet/minecraft/client/Camera;ILnet/minecraft/client/DeltaTracker;FLnet/minecraft/client/multiplayer/ClientLevel;)Lorg/joml/Vector4f;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/fog/FogRenderer;updateBuffer(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"))
    private void bbs$recordedFog(FogRenderer renderer, ByteBuffer buffer, int position, Vector4f color, float airStart, float airEnd, float viewStart, float viewEnd, float skyEnd, float cloudEnd, Operation<Void> original)
    {
        PovFog fog = PovFog.current();

        if (fog == null)
        {
            original.call(renderer, buffer, position, color, airStart, airEnd, viewStart, viewEnd, skyEnd, cloudEnd);

            return;
        }

        /* The same color is given back to clear the screen */
        color.mul(fog.brightness(), fog.brightness(), fog.brightness(), 1F);
        original.call(renderer, buffer, position, color, fog.start(), fog.end(), fog.start(), fog.end(), fog.skyEnd(), fog.skyEnd());
    }
}
