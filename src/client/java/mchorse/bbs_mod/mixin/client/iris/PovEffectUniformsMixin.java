package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.PovScreenEffects;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.LightType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import org.joml.Vector2i;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.CommonUniforms", remap = false)
public class PovEffectUniformsMixin
{
    @Inject(method = "getNightVision", at = @At("HEAD"), cancellable = true)
    private static void bbs$nightVision(CallbackInfoReturnable<Float> info)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        if (frame != null)
        {
            info.setReturnValue(PovScreenEffects.strength(frame, "night_vision"));
        }
    }

    @Inject(method = "getDarknessFactor", at = @At("HEAD"), cancellable = true)
    private static void bbs$darkness(CallbackInfoReturnable<Float> info)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        if (frame != null)
        {
            info.setReturnValue(PovScreenEffects.strength(frame, "darkness"));
        }
    }

    @Inject(method = "getBlindness", at = @At("HEAD"), cancellable = true)
    private static void bbs$blindness(CallbackInfoReturnable<Float> info)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        if (frame != null)
        {
            info.setReturnValue(PovScreenEffects.strength(frame, "blindness"));
        }
    }

    @Inject(method = "getEyeBrightness", at = @At("HEAD"), cancellable = true)
    private static void bbs$cameraLight(CallbackInfoReturnable<Vector2i> info)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        MinecraftClient client = MinecraftClient.getInstance();
        if (frame != null && client.world != null)
        {
            BlockPos position = BlockPos.ofFloored(client.gameRenderer.getCamera().getCameraPos());
            info.setReturnValue(new Vector2i(client.world.getLightLevel(LightType.BLOCK, position) * 16,
                client.world.getLightLevel(LightType.SKY, position) * 16));
        }
    }
}
