package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.SkyPictureRenderer;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Matrix4f;

/** What the {@link SkyCurves} change of the sky and the clouds of the game. */
@Mixin(value = WorldRenderer.class, priority = 1100)
public class SkyRendererMixin
{
    /** How many blocks the clouds move in a tick, and after how many they are at the same place. */
    private static final double BBS$CLOUDS_SPEED = 0.03D;
    private static final double BBS$CLOUDS_PERIOD = 3072D;

    @Shadow private int ticks;

    /** Shader packs draw their own sky. */
    @Inject(method = "renderSky(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FLnet/minecraft/client/render/Camera;ZLjava/lang/Runnable;)V", at = @At("HEAD"), cancellable = true)
    private void bbs$drawPicture(Matrix4f view, Matrix4f projection, float delta, Camera camera, boolean thickFog, Runnable fog, CallbackInfo info)
    {
        if (!BBSRendering.isChromaSkyEnabled() && !BBSRendering.isIrisShadersEnabled() && SkyPictureRenderer.render(projection))
        {
            info.cancel();
        }
    }

    /** The stars are the last that has a color of its own. */
    @WrapOperation(method = "renderSky(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FLnet/minecraft/client/render/Camera;ZLjava/lang/Runnable;)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;setShaderColor(FFFF)V", ordinal = 3))
    private void bbs$colorStars(float red, float green, float blue, float alpha, Operation<Void> original)
    {
        Integer argb = BBSRendering.getSkyColor(SkyCurves.STARS_COLOR);

        if (argb == null)
        {
            original.call(red, green, blue, alpha);

            return;
        }

        /* The game has them at half of their strength at midnight */
        Color color = Color.rgba(argb);

        original.call(color.r, color.g, color.b, Math.min(1F, alpha * 2F));
    }

    /** From outside, as Sodium has clouds of its own. */
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/render/WorldRenderer;renderClouds(Lnet/minecraft/client/util/math/MatrixStack;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FDDD)V"))
    private void bbs$moveClouds(WorldRenderer renderer, MatrixStack stack, Matrix4f view, Matrix4f projection, float delta, double x, double y, double z, Operation<Void> original)
    {
        Double shown = BBSRendering.getSkyNumber(SkyCurves.CLOUDS);
        Double offset = BBSRendering.getSkyNumber(SkyCurves.CLOUDS_OFFSET);

        if (shown != null && shown == 0D)
        {
            return;
        }

        if (offset == null)
        {
            original.call(renderer, stack, view, projection, delta, x, y, z);

            return;
        }

        int last = this.ticks;
        double time = (offset - Math.floor(offset / BBS$CLOUDS_PERIOD) * BBS$CLOUDS_PERIOD) / BBS$CLOUDS_SPEED;

        this.ticks = (int) time;

        try
        {
            original.call(renderer, stack, view, projection, (float) (time - this.ticks), x, y, z);
        }
        finally
        {
            this.ticks = last;
        }
    }
}
