package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.world.level.MoonPhase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector4f;
import org.joml.Vector4fc;

import com.mojang.blaze3d.vertex.PoseStack;

/** What the {@link SkyCurves} change of the sun, the moon and the stars of the game. */
@Mixin(SkyRenderer.class)
public class SkyRendererMixin
{
    @Unique
    private static final String BBS$WRITE = "Lnet/minecraft/client/renderer/DynamicUniforms;write(Lorg/joml/Matrix4fc;Lorg/joml/Vector4fc;Lorg/joml/Vector3fc;Lorg/joml/Matrix4fc;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;";

    @ModifyArg(method = "renderStars", index = 1, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/DynamicUniforms;writeTransform(Lorg/joml/Matrix4fc;Lorg/joml/Vector4fc;Lorg/joml/Vector3fc;Lorg/joml/Matrix4fc;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"))
    private Vector4fc bbs$colorStars(Vector4fc last)
    {
        Integer argb = BBSRendering.getSkyColor(SkyCurves.STARS_COLOR);

        if (argb == null)
        {
            return last;
        }

        /* The game has them at half of their strength at midnight */
        Color color = Color.rgba(argb);

        return new Vector4f(color.r, color.g, color.b, Math.min(1F, last.w() * 2F));
    }

    @Inject(method = "renderSun", at = @At("HEAD"), cancellable = true)
    private void bbs$hideSun(float alpha, PoseStack matrices, CallbackInfo info)
    {
        bbs$hide(SkyCurves.SUN, info);
    }

    @Inject(method = "renderMoon", at = @At("HEAD"), cancellable = true)
    private void bbs$hideMoon(MoonPhase phase, float alpha, PoseStack matrices, CallbackInfo info)
    {
        bbs$hide(SkyCurves.MOON, info);
    }

    @ModifyVariable(method = "renderMoon", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private MoonPhase bbs$pickMoonPhase(MoonPhase last)
    {
        Double phase = BBSRendering.getSkyNumber(SkyCurves.MOON_PHASE);

        return phase == null ? last : MoonPhase.values()[Math.floorMod((int) Math.floor(phase), MoonPhase.values().length)];
    }

    @ModifyArg(method = "renderSun", index = 1, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/DynamicUniforms;writeTransform(Lorg/joml/Matrix4fc;Lorg/joml/Vector4fc;Lorg/joml/Vector3fc;Lorg/joml/Matrix4fc;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"))
    private Vector4fc bbs$colorSun(Vector4fc last)
    {
        return bbs$tint(SkyCurves.SUN_COLOR, last);
    }

    @ModifyArg(method = "renderMoon", index = 1, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/DynamicUniforms;writeTransform(Lorg/joml/Matrix4fc;Lorg/joml/Vector4fc;Lorg/joml/Vector3fc;Lorg/joml/Matrix4fc;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"))
    private Vector4fc bbs$colorMoon(Vector4fc last)
    {
        return bbs$tint(SkyCurves.MOON_COLOR, last);
    }

    @WrapOperation(method = "renderSun", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4fStack;scale(FFF)Lorg/joml/Matrix4f;"))
    private Matrix4f bbs$placeSun(Matrix4fStack stack, float x, float y, float z, Operation<Matrix4f> original)
    {
        return bbs$place(SkyCurves.SUN_SIZE, SkyCurves.SUN_ANGLE, stack, x, y, z, original);
    }

    @WrapOperation(method = "renderMoon", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4fStack;scale(FFF)Lorg/joml/Matrix4f;"))
    private Matrix4f bbs$placeMoon(Matrix4fStack stack, float x, float y, float z, Operation<Matrix4f> original)
    {
        return bbs$place(SkyCurves.MOON_SIZE, SkyCurves.MOON_ANGLE, stack, x, y, z, original);
    }

    /** Each one is a square over the center of its own side of the sky. */
    @Unique
    private static Matrix4f bbs$place(String sizeId, String angleId, Matrix4fStack stack, float x, float y, float z, Operation<Matrix4f> original)
    {
        Double size = BBSRendering.getSkyNumber(sizeId);
        Double angle = BBSRendering.getSkyNumber(angleId);
        float scale = size == null ? 1F : (float) Math.max(0D, size);

        if (angle != null)
        {
            stack.rotateY((float) Math.toRadians(angle));
        }

        return original.call(stack, x * scale, y, z * scale);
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
    private static Vector4fc bbs$tint(String tint, Vector4fc last)
    {
        Integer argb = BBSRendering.getSkyColor(tint);

        if (argb == null)
        {
            return last;
        }

        Color color = Color.rgba(argb);

        return new Vector4f(color.r, color.g, color.b, color.a * last.w());
    }
}
