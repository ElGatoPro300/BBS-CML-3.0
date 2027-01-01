package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.world.ClientWorld;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import org.joml.Vector4f;

import java.nio.ByteBuffer;

/** The fog that a film gives to the air. It goes before {@link ChromaSkyFogMixin}, whose effects are over any fog. */
@Mixin(value = FogRenderer.class, priority = 900)
public class SkyFogMixin
{
    /** How much of the distance the fog takes when nothing says it. */
    @Unique
    private static final double BBS$FOG_SIZE = 0.2D;

    @Inject(method = "getFogColor", at = @At("RETURN"), cancellable = true)
    private void bbs$colorFog(Camera camera, float delta, ClientWorld world, int distance, float darkness, CallbackInfoReturnable<Vector4f> info)
    {
        Integer argb = camera.getSubmersionType() == CameraSubmersionType.NONE ? BBSRendering.getSkyColor(SkyCurves.FOG_COLOR) : null;

        if (argb != null)
        {
            Color color = Color.rgba(argb);

            info.setReturnValue(new Vector4f(color.r, color.g, color.b, info.getReturnValue().w));
        }
    }

    /** The end of the sky is only its horizon, it stays. */
    @WrapOperation(method = "applyFog(Lnet/minecraft/client/render/Camera;ILnet/minecraft/client/render/RenderTickCounter;FLnet/minecraft/client/world/ClientWorld;)Lorg/joml/Vector4f;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/fog/FogRenderer;applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"))
    private void bbs$placeFog(FogRenderer renderer, ByteBuffer buffer, int position, Vector4f color, float airStart, float airEnd, float viewStart, float viewEnd, float skyEnd, float cloudEnd, Operation<Void> original, @Local(argsOnly = true) Camera camera)
    {
        /* The fog would let through what is behind the film */
        if (BBSModClient.getVideoRecorder().getMatte().isPlain())
        {
            original.call(renderer, buffer, position, color, Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, skyEnd, cloudEnd);

            return;
        }

        Double distance = camera.getSubmersionType() == CameraSubmersionType.NONE ? BBSRendering.getSkyNumber(SkyCurves.FOG_DISTANCE) : null;

        if (distance == null)
        {
            original.call(renderer, buffer, position, color, airStart, airEnd, viewStart, viewEnd, skyEnd, cloudEnd);

            return;
        }

        Double size = BBSRendering.getSkyNumber(SkyCurves.FOG_SIZE);
        double end = Math.max(0D, distance);
        float start = (float) (end - Math.max(0D, size == null ? end * BBS$FOG_SIZE : size));

        /* There are two of them, and the stronger one is seen */
        original.call(renderer, buffer, position, color, start, (float) end, start, (float) end, skyEnd, cloudEnd);
    }
}
