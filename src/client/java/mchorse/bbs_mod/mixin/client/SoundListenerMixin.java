package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.utils.VideoRecorder;

import net.minecraft.client.sound.SoundListener;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Mutes the output without changing the listener volume used by Minecraft's sound lifecycle. */
@Mixin(SoundListener.class)
public abstract class SoundListenerMixin
{
    @ModifyArg(method = "setVolume", at = @At(value = "INVOKE", target = "Lorg/lwjgl/openal/AL10;alListenerf(IF)V", remap = false), index = 1)
    private float bbs$muteRenderPlayback(float volume)
    {
        VideoRecorder recorder = BBSModClient.getVideoRecorder();

        return recorder != null && recorder.isPlaybackMuted() ? 0F : volume;
    }
}
