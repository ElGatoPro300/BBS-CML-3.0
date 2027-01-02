package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovFog;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.sugar.Local;

import org.joml.Vector4f;

/** The recorded blindness and darkness, after {@link SkyFogMixin}: they are over any fog. */
@Mixin(value = FogRenderer.class, priority = 950)
public abstract class PovFogDistanceMixin
{
    @Inject(method = "setupFog(Lnet/minecraft/client/Camera;ILnet/minecraft/client/DeltaTracker;FLnet/minecraft/client/multiplayer/ClientLevel;)Lorg/joml/Vector4f;",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;getDevice()Lcom/mojang/blaze3d/systems/GpuDevice;"))
    private void bbs$recordedFog(Camera camera, int viewDistance, DeltaTracker deltaTracker, float skyDarkness, ClientLevel level, CallbackInfoReturnable<Vector4f> info, @Local Vector4f color, @Local FogData data)
    {
        PovFog fog = PovFog.current();

        if (fog == null)
        {
            return;
        }

        /* The same color is given back to clear the screen */
        color.mul(fog.brightness(), fog.brightness(), fog.brightness(), 1F);
        data.environmentalStart = fog.start();
        data.environmentalEnd = fog.end();
        data.renderDistanceStart = fog.start();
        data.renderDistanceEnd = fog.end();
        data.skyEnd = fog.skyEnd();
        data.cloudEnd = fog.skyEnd();
    }
}
