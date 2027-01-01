package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.utils.VideoRecorder;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.mojang.blaze3d.audio.Listener;

/** Mutes the output without changing the listener volume used by Minecraft's sound lifecycle. */
@Mixin(Listener.class)
public abstract class SoundListenerMixin
{
    @ModifyArg(method = "setGain", at = @At(value = "INVOKE", target = "Lorg/lwjgl/openal/AL10;alListenerf(IF)V", remap = false), index = 1)
    private float bbs$muteRenderPlayback(float volume)
    {
        VideoRecorder recorder = BBSModClient.getVideoRecorder();

        return recorder != null && recorder.isPlaybackMuted() ? 0F : volume;
    }
}
