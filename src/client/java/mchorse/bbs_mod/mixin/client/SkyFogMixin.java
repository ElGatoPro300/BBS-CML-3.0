package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.CameraSubmersionType;
import net.minecraft.client.world.ClientWorld;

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
@Mixin(value = BackgroundRenderer.class, priority = 900)
public class SkyFogMixin
{
    /** How much of the distance the fog takes when nothing says it. */
    private static final double BBS$FOG_SIZE = 0.2D;

    @Shadow private static float red;
    @Shadow private static float green;
    @Shadow private static float blue;

    /** At sunset the fog takes the color of the sun as much as the camera looks at it, and each side of a 360° picture looks elsewhere: there would be a line between them. */
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;getHorizontalPlane()Lorg/joml/Vector3f;"))
    private static Vector3f bbs$samePanoramaFog(Camera camera, Operation<Vector3f> original)
    {
        return BBSModClient.getVideoRecorder().getPanorama().isRendering() ? new Vector3f() : original.call(camera);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private static void bbs$colorFog(Camera camera, float delta, ClientWorld world, int distance, float darkness, CallbackInfo info)
    {
        Integer argb = camera.getSubmersionType() == CameraSubmersionType.NONE ? BBSRendering.getSkyColor(SkyCurves.FOG_COLOR) : null;

        if (argb != null)
        {
            Color color = Color.rgba(argb);

            red = color.r;
            green = color.g;
            blue = color.b;

            RenderSystem.clearColor(red, green, blue, 0F);
        }
    }

    @Inject(method = "applyFog", at = @At("TAIL"))
    private static void bbs$placeFog(Camera camera, BackgroundRenderer.FogType type, float view, boolean thick, float delta, CallbackInfo info)
    {
        /* The one of the sky is only its horizon */
        Double distance = type == BackgroundRenderer.FogType.FOG_SKY || camera.getSubmersionType() != CameraSubmersionType.NONE ? null : BBSRendering.getSkyNumber(SkyCurves.FOG_DISTANCE);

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
