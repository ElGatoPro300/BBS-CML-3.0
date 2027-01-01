package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.material.FogType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

/** The fog that a film gives to the air. It goes before {@link PovFogMixin}, whose effects are over any fog. */
@Mixin(value = FogRenderer.class, priority = 900)
public class SkyFogMixin
{
    /** How much of the distance the fog takes when nothing says it. */
    private static final double BBS$FOG_SIZE = 0.2D;

    @Shadow private static float fogRed;
    @Shadow private static float fogGreen;
    @Shadow private static float fogBlue;

    /** At sunset the fog takes the color of the sun as much as the camera looks at it, and each side of a 360° picture looks elsewhere: there would be a line between them. */
    @WrapOperation(method = "setupColor", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getLookVector()Lorg/joml/Vector3f;"))
    private static Vector3f bbs$samePanoramaFog(Camera camera, Operation<Vector3f> original)
    {
        return BBSModClient.getVideoRecorder().getPanorama().isRendering() ? new Vector3f() : original.call(camera);
    }

    @Inject(method = "setupColor", at = @At("TAIL"))
    private static void bbs$colorFog(Camera camera, float delta, ClientLevel world, int distance, float darkness, CallbackInfo info)
    {
        Integer argb = camera.getFluidInCamera() == FogType.NONE ? BBSRendering.getSkyColor(SkyCurves.FOG_COLOR) : null;

        if (argb != null)
        {
            Color color = Color.rgba(argb);

            fogRed = color.r;
            fogGreen = color.g;
            fogBlue = color.b;

            RenderSystem.clearColor(fogRed, fogGreen, fogBlue, 0F);
        }
    }

    @Inject(method = "setupFog", at = @At("TAIL"))
    private static void bbs$placeFog(Camera camera, FogRenderer.FogMode type, float view, boolean thick, float delta, CallbackInfo info)
    {
        /* The one of the sky is only its horizon */
        Double distance = type == FogRenderer.FogMode.FOG_SKY || camera.getFluidInCamera() != FogType.NONE ? null : BBSRendering.getSkyNumber(SkyCurves.FOG_DISTANCE);

        if (distance != null)
        {
            Double size = BBSRendering.getSkyNumber(SkyCurves.FOG_SIZE);
            double end = Math.max(0D, distance);

            RenderSystem.setShaderFogStart((float) (end - Math.max(0D, size == null ? end * BBS$FOG_SIZE : size)));
            RenderSystem.setShaderFogEnd((float) end);
        }

        /* The fog would let through what is behind the film */
        if (BBSModClient.getVideoRecorder().getMatte().isPlain())
        {
            RenderSystem.setShaderFogStart(Float.MAX_VALUE);
            RenderSystem.setShaderFogEnd(Float.MAX_VALUE);
        }
    }
}
