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

/** The fog that a film gives to the air. It goes before {@link ChromaSkyFogMixin}, whose effects are over any fog. */
@Mixin(value = FogRenderer.class, priority = 900)
public class SkyFogMixin
{
    /** How much of the distance the fog takes when nothing says it. */
    @Unique
    private static final double BBS$FOG_SIZE = 0.2D;

    @Inject(method = "setupFog", at = @At("RETURN"))
    private void bbs$placeFog(Camera camera, int viewDistance, DeltaTracker deltaTracker, float skyDarkness, ClientLevel level, boolean bossFog, CallbackInfoReturnable<FogData> info)
    {
        if (camera.getFogType() != FogType.NONE)
        {
            return;
        }

        FogData data = info.getReturnValue();
        Integer argb = BBSRendering.getSkyColor(SkyCurves.FOG_COLOR);
        Double distance = BBSRendering.getSkyNumber(SkyCurves.FOG_DISTANCE);

        if (argb != null)
        {
            Color color = Color.rgba(argb);

            data.color.set(color.r, color.g, color.b, data.color.w);
        }

        if (distance == null)
        {
            return;
        }

        Double size = BBSRendering.getSkyNumber(SkyCurves.FOG_SIZE);
        double end = Math.max(0D, distance);
        float start = (float) (end - Math.max(0D, size == null ? end * BBS$FOG_SIZE : size));

        /* There are two of them, and the stronger one is seen. The end of the sky is only its horizon, it stays */
        data.environmentalStart = start;
        data.environmentalEnd = (float) end;
        data.renderDistanceStart = start;
        data.renderDistanceEnd = (float) end;
    }

    /** The fog would let through what is behind the film. */
    @Inject(method = "setupFog", at = @At("RETURN"))
    private void bbs$clearPlainFog(CallbackInfoReturnable<FogData> info)
    {
        if (!BBSModClient.getVideoRecorder().getMatte().isPlain())
        {
            return;
        }

        FogData data = info.getReturnValue();

        data.environmentalStart = Float.MAX_VALUE;
        data.environmentalEnd = Float.MAX_VALUE;
        data.renderDistanceStart = Float.MAX_VALUE;
        data.renderDistanceEnd = Float.MAX_VALUE;
    }
}
