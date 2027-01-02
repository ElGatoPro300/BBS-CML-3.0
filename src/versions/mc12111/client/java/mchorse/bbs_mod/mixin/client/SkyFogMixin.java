package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.material.FogType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.sugar.Local;

import org.joml.Vector4f;

/** The fog that a film gives to the air. It goes before {@link ChromaSkyFogMixin}, whose effects are over any fog. */
@Mixin(value = FogRenderer.class, priority = 900)
public class SkyFogMixin
{
    /** How much of the distance the fog takes when nothing says it. */
    @Unique
    private static final double BBS$FOG_SIZE = 0.2D;

    @Inject(method = "computeFogColor", at = @At("RETURN"), cancellable = true)
    private void bbs$colorFog(Camera camera, float delta, ClientLevel world, int distance, float darkness, CallbackInfoReturnable<Vector4f> info)
    {
        Integer argb = camera.getFluidInCamera() == FogType.NONE ? BBSRendering.getSkyColor(SkyCurves.FOG_COLOR) : null;

        if (argb != null)
        {
            Color color = Color.rgba(argb);

            info.setReturnValue(new Vector4f(color.r, color.g, color.b, info.getReturnValue().w));
        }
    }

    /** Before the game writes it, and before Sodium reads it for the terrain. The end of the sky is only its horizon, it stays. */
    @Inject(method = "setupFog(Lnet/minecraft/client/Camera;ILnet/minecraft/client/DeltaTracker;FLnet/minecraft/client/multiplayer/ClientLevel;)Lorg/joml/Vector4f;",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;getDevice()Lcom/mojang/blaze3d/systems/GpuDevice;"))
    private void bbs$placeFog(Camera camera, int viewDistance, DeltaTracker deltaTracker, float skyDarkness, ClientLevel level, CallbackInfoReturnable<Vector4f> info, @Local FogData data)
    {
        /* The fog would let through what is behind the film */
        if (BBSModClient.getVideoRecorder().getMatte().isPlain())
        {
            data.environmentalStart = Float.MAX_VALUE;
            data.environmentalEnd = Float.MAX_VALUE;
            data.renderDistanceStart = Float.MAX_VALUE;
            data.renderDistanceEnd = Float.MAX_VALUE;

            return;
        }

        Double distance = camera.getFluidInCamera() == FogType.NONE ? BBSRendering.getSkyNumber(SkyCurves.FOG_DISTANCE) : null;

        if (distance == null)
        {
            return;
        }

        Double size = BBSRendering.getSkyNumber(SkyCurves.FOG_SIZE);
        double end = Math.max(0D, distance);
        float start = (float) (end - Math.max(0D, size == null ? end * BBS$FOG_SIZE : size));

        /* There are two of them, and the stronger one is seen */
        data.environmentalStart = start;
        data.environmentalEnd = (float) end;
        data.renderDistanceStart = start;
        data.renderDistanceEnd = (float) end;
    }
}
