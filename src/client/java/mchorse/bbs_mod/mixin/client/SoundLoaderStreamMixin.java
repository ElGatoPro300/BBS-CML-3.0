package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.FollowingSoundInstance;
import mchorse.bbs_mod.film.SkippingAudioStream;
import mchorse.bbs_mod.film.StreamedSoundPhase;

import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.ResourceLocation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

/** The stream of a long sound that a loop joined in the middle starts is given without the part that would have played already. */
@Mixin(SoundBufferLibrary.class)
public class SoundLoaderStreamMixin
{
    @Inject(method = "getStream", at = @At("RETURN"), cancellable = true)
    private void bbs$skip(ResourceLocation id, boolean repeatInstantly, CallbackInfoReturnable<CompletableFuture<AudioStream>> info)
    {
        if (StreamedSoundPhase.current instanceof FollowingSoundInstance sound)
        {
            double seconds = sound.streamSkipSeconds();

            if (seconds > 0D)
            {
                info.setReturnValue(info.getReturnValue().thenApply((stream) -> new SkippingAudioStream(stream, seconds)));
            }
        }
    }
}
