package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SkyRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** What the {@link SkyCurves} change of the sun, the moon and the stars of the game. */
@Mixin(SkyRenderer.class)
public class SkyRendererMixin
{
    @WrapOperation(method = "renderStars", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;setShaderColor(FFFF)V", ordinal = 0))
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

    @Inject(method = "renderSun", at = @At("HEAD"), cancellable = true)
    private void bbs$hideSun(float alpha, MultiBufferSource consumers, PoseStack matrices, CallbackInfo info)
    {
        bbs$hide(SkyCurves.SUN, info);
    }

    @Inject(method = "renderMoon", at = @At("HEAD"), cancellable = true)
    private void bbs$hideMoon(int phase, float alpha, MultiBufferSource consumers, PoseStack matrices, CallbackInfo info)
    {
        bbs$hide(SkyCurves.MOON, info);
    }

    @ModifyVariable(method = "renderMoon", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int bbs$pickMoonPhase(int last)
    {
        Double phase = BBSRendering.getSkyNumber(SkyCurves.MOON_PHASE);

        return phase == null ? last : Math.floorMod((int) Math.floor(phase), 8);
    }

    @WrapOperation(method = "renderSun", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/ARGB;white(F)I"))
    private int bbs$colorSun(float alpha, Operation<Integer> original)
    {
        return bbs$tint(SkyCurves.SUN_COLOR, alpha, original);
    }

    @WrapOperation(method = "renderMoon", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/ARGB;white(F)I"))
    private int bbs$colorMoon(float alpha, Operation<Integer> original)
    {
        return bbs$tint(SkyCurves.MOON_COLOR, alpha, original);
    }

    /** The sun is over the center of the sky and the moon under it. */
    @WrapOperation(method = {"renderSun", "renderMoon"}, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;addVertex(Lorg/joml/Matrix4f;FFF)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
    private VertexConsumer bbs$placeSunAndMoon(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, Operation<VertexConsumer> original)
    {
        boolean sun = y > 0F;
        Double size = BBSRendering.getSkyNumber(sun ? SkyCurves.SUN_SIZE : SkyCurves.MOON_SIZE);
        Double angle = BBSRendering.getSkyNumber(sun ? SkyCurves.SUN_ANGLE : SkyCurves.MOON_ANGLE);

        if (size == null && angle == null)
        {
            return original.call(consumer, matrix, x, y, z);
        }

        double scale = size == null ? 1D : Math.max(0D, size);
        double turn = angle == null ? 0D : Math.toRadians(sun ? -angle : angle);
        double cos = Math.cos(turn) * scale;
        double sin = Math.sin(turn) * scale;

        return original.call(consumer, matrix, (float) (x * cos - z * sin), y, (float) (x * sin + z * cos));
    }

    @Unique
    private static void bbs$hide(String shown, CallbackInfo info)
    {
        Double visible = BBSRendering.getSkyNumber(shown);

        if (visible != null && visible == 0D)
        {
            info.cancel();
        }
    }

    @Unique
    private static int bbs$tint(String tint, float alpha, Operation<Integer> original)
    {
        Integer argb = BBSRendering.getSkyColor(tint);

        if (argb == null)
        {
            return original.call(alpha);
        }

        Color color = Color.rgba(argb);

        color.a *= alpha;

        return color.getARGBColor();
    }
}
