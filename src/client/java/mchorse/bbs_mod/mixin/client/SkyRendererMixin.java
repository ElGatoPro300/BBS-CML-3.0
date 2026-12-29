package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.SkyPictureRenderer;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferBuilder.BuiltBuffer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

/** What the {@link SkyCurves} change of the sky and the clouds of the game. */
@Mixin(value = WorldRenderer.class, priority = 1100)
public class SkyRendererMixin
{
    /** How many blocks the clouds move in a tick, and after how many they are at the same place. */
    private static final double BBS$CLOUDS_SPEED = 0.03D;
    private static final double BBS$CLOUDS_PERIOD = 3072D;

    @Shadow private int ticks;

    /** Shader packs draw their own sky. */
    @Inject(method = "renderSky(Lnet/minecraft/client/util/math/MatrixStack;Lorg/joml/Matrix4f;FLnet/minecraft/client/render/Camera;ZLjava/lang/Runnable;)V", at = @At("HEAD"), cancellable = true)
    private void bbs$drawPicture(MatrixStack view, Matrix4f projection, float delta, Camera camera, boolean thickFog, Runnable fog, CallbackInfo info)
    {
        if (!BBSRendering.isChromaSkyEnabled() && !BBSRendering.isIrisShadersEnabled() && SkyPictureRenderer.render(projection))
        {
            info.cancel();
        }
    }

    /** The stars are the last that has a color of its own. */
    @WrapOperation(method = "renderSky(Lnet/minecraft/client/util/math/MatrixStack;Lorg/joml/Matrix4f;FLnet/minecraft/client/render/Camera;ZLjava/lang/Runnable;)V",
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

    /** The sun is over the center of the sky and the moon under it. */
    @WrapOperation(method = "renderSky(Lnet/minecraft/client/util/math/MatrixStack;Lorg/joml/Matrix4f;FLnet/minecraft/client/render/Camera;ZLjava/lang/Runnable;)V",
        slice = @Slice(from = @At(value = "FIELD", target = "Lnet/minecraft/client/render/WorldRenderer;SUN:Lnet/minecraft/util/Identifier;")),
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/BufferBuilder;vertex(Lorg/joml/Matrix4f;FFF)Lnet/minecraft/client/render/VertexConsumer;"))
    private VertexConsumer bbs$placeSunAndMoon(BufferBuilder builder, Matrix4f matrix, float x, float y, float z, Operation<VertexConsumer> original)
    {
        boolean sun = y > 0F;
        Double size = BBSRendering.getSkyNumber(sun ? SkyCurves.SUN_SIZE : SkyCurves.MOON_SIZE);
        Double angle = BBSRendering.getSkyNumber(sun ? SkyCurves.SUN_ANGLE : SkyCurves.MOON_ANGLE);

        if (size == null && angle == null)
        {
            return original.call(builder, matrix, x, y, z);
        }

        double scale = size == null ? 1D : Math.max(0D, size);
        double turn = angle == null ? 0D : Math.toRadians(sun ? -angle : angle);
        double cos = Math.cos(turn) * scale;
        double sin = Math.sin(turn) * scale;

        return original.call(builder, matrix, (float) (x * cos - z * sin), y, (float) (x * sin + z * cos));
    }

    @WrapOperation(method = "renderSky(Lnet/minecraft/client/util/math/MatrixStack;Lorg/joml/Matrix4f;FLnet/minecraft/client/render/Camera;ZLjava/lang/Runnable;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/BufferRenderer;drawWithGlobalProgram(Lnet/minecraft/client/render/BufferBuilder$BuiltBuffer;)V", ordinal = 1))
    private void bbs$colorSun(BuiltBuffer buffer, Operation<Void> original)
    {
        bbs$draw(SkyCurves.SUN, SkyCurves.SUN_COLOR, buffer, original);
    }

    @WrapOperation(method = "renderSky(Lnet/minecraft/client/util/math/MatrixStack;Lorg/joml/Matrix4f;FLnet/minecraft/client/render/Camera;ZLjava/lang/Runnable;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/BufferRenderer;drawWithGlobalProgram(Lnet/minecraft/client/render/BufferBuilder$BuiltBuffer;)V", ordinal = 2))
    private void bbs$colorMoon(BuiltBuffer buffer, Operation<Void> original)
    {
        bbs$draw(SkyCurves.MOON, SkyCurves.MOON_COLOR, buffer, original);
    }

    @WrapOperation(method = "renderSky(Lnet/minecraft/client/util/math/MatrixStack;Lorg/joml/Matrix4f;FLnet/minecraft/client/render/Camera;ZLjava/lang/Runnable;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/world/ClientWorld;getMoonPhase()I"))
    private int bbs$pickMoonPhase(ClientWorld world, Operation<Integer> original)
    {
        Double phase = BBSRendering.getSkyNumber(SkyCurves.MOON_PHASE);

        return phase == null ? original.call(world) : Math.floorMod((int) Math.floor(phase), 8);
    }

    @Unique
    private static void bbs$draw(String shown, String tint, BuiltBuffer buffer, Operation<Void> original)
    {
        Double visible = BBSRendering.getSkyNumber(shown);
        Integer argb = BBSRendering.getSkyColor(tint);

        if (visible != null && visible == 0D)
        {
            buffer.release();

            return;
        }

        if (argb == null)
        {
            original.call(buffer);

            return;
        }

        Color color = Color.rgba(argb);
        float[] last = RenderSystem.getShaderColor().clone();

        RenderSystem.setShaderColor(last[0] * color.r, last[1] * color.g, last[2] * color.b, last[3] * color.a);
        original.call(buffer);
        RenderSystem.setShaderColor(last[0], last[1], last[2], last[3]);
    }

    /** From outside, as Sodium has clouds of its own. */
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/render/WorldRenderer;renderClouds(Lnet/minecraft/client/util/math/MatrixStack;Lorg/joml/Matrix4f;FDDD)V"))
    private void bbs$moveClouds(WorldRenderer renderer, MatrixStack stack, Matrix4f projection, float delta, double x, double y, double z, Operation<Void> original)
    {
        Double shown = BBSRendering.getSkyNumber(SkyCurves.CLOUDS);
        Double offset = BBSRendering.getSkyNumber(SkyCurves.CLOUDS_OFFSET);

        if (shown != null && shown == 0D)
        {
            return;
        }

        if (offset == null)
        {
            original.call(renderer, stack, projection, delta, x, y, z);

            return;
        }

        int last = this.ticks;
        double time = (offset - Math.floor(offset / BBS$CLOUDS_PERIOD) * BBS$CLOUDS_PERIOD) / BBS$CLOUDS_SPEED;

        this.ticks = (int) time;

        try
        {
            original.call(renderer, stack, projection, (float) (time - this.ticks), x, y, z);
        }
        finally
        {
            this.ticks = last;
        }
    }
}
