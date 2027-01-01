package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.actions.ClientSoundBridge;
import mchorse.bbs_mod.mixin.client.EntityTrackingSoundInstanceAccessor;
import mchorse.bbs_mod.platform.ClientCalls;
import mchorse.bbs_mod.platform.PlatformSoundListener;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;

/**
 * Hears the sounds the game plays during a take, the way the subtitles do, and keeps the ones
 * that can belong to an entity until the capture drains them each tick. A sound that follows an
 * entity says whose it is; the others come with a position only.
 *
 * <p>The variant a sound played is read from the sound the game already picked, and a seed that
 * makes the same sound event pick that variant again is searched, so the clip made from it
 * always plays the same variant.</p>
 */
final class MobSoundDetector implements PlatformSoundListener
{
    /** How many seeds are tried to find the one that gives back the variant that was heard. */
    private static final int SEED_SEARCH = 4096;

    /** A sound that was heard: where, how, the entity it follows (-1 when it follows none) and the instance the game plays, to see when it stops. */
    record Heard(String soundId, String category, double x, double y, double z, float volume, float pitch, long seed, int followedEntityId, SoundInstance instance)
    {}

    private final List<Heard> heard = new ArrayList<>();
    private boolean listening;

    void start()
    {
        if (!this.listening)
        {
            Minecraft.getInstance().getSoundManager().addListener(this);
            this.listening = true;
        }
    }

    void stop()
    {
        if (this.listening)
        {
            Minecraft.getInstance().getSoundManager().removeListener(this);
            this.listening = false;
        }

        this.heard.clear();
    }

    /** What was heard since the last call. */
    List<Heard> drain()
    {
        if (this.heard.isEmpty())
        {
            return List.of();
        }

        List<Heard> result = new ArrayList<>(this.heard);

        this.heard.clear();

        return result;
    }

    @Override
    public void onSound(SoundInstance sound, WeighedSoundEvents set)
    {
        String id = ClientCalls.id(sound).toString();
        String category = sound.getSource().name();

        /* What a clip of the film plays is not something an entity did */
        if (ClientSoundBridge.isPlaying())
        {
            return;
        }

        /* Interface sounds and loops (a minecart) are not what an entity says */
        if (sound.isRelative() || sound.isLooping() || !MobSoundFilter.shouldRecord(id) || !MobSoundFilter.isEntityCategory(category))
        {
            return;
        }

        int followed = sound instanceof EntityBoundSoundInstance tracking ? ((EntityTrackingSoundInstanceAccessor) tracking).bbs$getEntity().getId() : -1;

        this.heard.add(new Heard(id, category, sound.getX(), sound.getY(), sound.getZ(), sound.getVolume(), sound.getPitch(), findSeed(set, sound.getSound()), followed, sound));
    }

    /** The first seed that makes the sound set pick the variant that was heard; 0 when none does. */
    private static long findSeed(WeighedSoundEvents set, Sound variant)
    {
        if (variant == null)
        {
            return 0L;
        }

        for (long seed = 0L; seed < SEED_SEARCH; seed++)
        {
            if (set.getSound(RandomSource.create(seed)) == variant)
            {
                return seed;
            }
        }

        return 0L;
    }
}
