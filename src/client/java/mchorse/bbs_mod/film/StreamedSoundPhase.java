package mchorse.bbs_mod.film;

import net.minecraft.client.resources.sounds.SoundInstance;

/**
 * The sound the sound system is starting right now. The system asks for the stream of a long sound inside the call that starts it, on the
 * game thread, so the loader can tell which sound the stream is for (and skip the part a loop joined in the middle has already played).
 */
public final class StreamedSoundPhase
{
    public static SoundInstance current;

    private StreamedSoundPhase()
    {}
}
