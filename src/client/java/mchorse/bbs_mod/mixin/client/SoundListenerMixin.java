package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.utils.VideoRecorder;

import net.minecraft.client.sound.SoundListener;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import org.lwjgl.openal.AL10;

/** Restores playback muting when Minecraft initializes a new audio context. */
@Mixin(SoundListener.class)
public abstract class SoundListenerMixin
{
    @Inject(method = "init", at = @At("RETURN"))
    private void bbs$muteRenderPlayback(CallbackInfo callback)
    {
        VideoRecorder recorder = BBSModClient.getVideoRecorder();

        AL10.alListenerf(AL10.AL_GAIN, recorder != null && recorder.isPlaybackMuted() ? 0F : 1F);
    }
}
