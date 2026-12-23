package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.StreamedSoundPhase;
import mchorse.bbs_mod.film.capture.CapturedEntityHider;

import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundSystem;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Notes the sound that is being started, for {@link SoundLoaderStreamMixin}, and leaves out the ones of the entities that a film hides. */
@Mixin(SoundSystem.class)
public class SoundSystemPlayMixin
{
    @Inject(method = "play(Lnet/minecraft/client/sound/SoundInstance;)Lnet/minecraft/client/sound/SoundSystem$PlayResult;", at = @At("HEAD"), cancellable = true)
    private void bbs$begin(SoundInstance sound, CallbackInfoReturnable<SoundSystem.PlayResult> info)
    {
        if (sound != null && CapturedEntityHider.silences(sound))
        {
            info.setReturnValue(SoundSystem.PlayResult.NOT_STARTED);

            return;
        }

        StreamedSoundPhase.current = sound;
    }

    @Inject(method = "play(Lnet/minecraft/client/sound/SoundInstance;)Lnet/minecraft/client/sound/SoundSystem$PlayResult;", at = @At("RETURN"))
    private void bbs$end(SoundInstance sound, CallbackInfoReturnable<SoundSystem.PlayResult> info)
    {
        StreamedSoundPhase.current = null;
    }
}
