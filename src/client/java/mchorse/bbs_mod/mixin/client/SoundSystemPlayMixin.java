package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.StreamedSoundPhase;
import mchorse.bbs_mod.film.capture.CapturedEntityHider;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Notes the sound that is being started, for {@link SoundLoaderStreamMixin}, and leaves out the ones of the entities that a film hides. */
@Mixin(SoundEngine.class)
public class SoundSystemPlayMixin
{
    @Inject(method = "play(Lnet/minecraft/client/resources/sounds/SoundInstance;)V", at = @At("HEAD"), cancellable = true)
    private void bbs$begin(SoundInstance sound, CallbackInfo info)
    {
        if (sound != null && CapturedEntityHider.silences(sound))
        {
            info.cancel();

            return;
        }

        StreamedSoundPhase.current = sound;
    }

    @Inject(method = "play(Lnet/minecraft/client/resources/sounds/SoundInstance;)V", at = @At("RETURN"))
    private void bbs$end(SoundInstance sound, CallbackInfo info)
    {
        StreamedSoundPhase.current = null;
    }
}
