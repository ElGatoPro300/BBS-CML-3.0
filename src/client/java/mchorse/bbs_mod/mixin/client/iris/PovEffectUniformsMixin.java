package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.PovScreenEffects;
import mchorse.bbs_mod.platform.Cameras;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;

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
        Minecraft client = Minecraft.getInstance();
        if (frame != null && client.level != null)
        {
            BlockPos position = BlockPos.containing(Cameras.position(client.gameRenderer.getMainCamera()));
            info.setReturnValue(new Vector2i(client.level.getBrightness(LightLayer.BLOCK, position) * 16,
                client.level.getBrightness(LightLayer.SKY, position) * 16));
        }
    }
}
