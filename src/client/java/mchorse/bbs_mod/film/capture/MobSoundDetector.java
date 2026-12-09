package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.actions.ClientSoundBridge;
import mchorse.bbs_mod.mixin.client.EntityTrackingSoundInstanceAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.EntityTrackingSoundInstance;
import net.minecraft.client.sound.Sound;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundInstanceListener;
import net.minecraft.client.sound.WeightedSoundSet;
import net.minecraft.util.math.random.Random;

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
final class MobSoundDetector implements SoundInstanceListener
{
    /** How many seeds are tried to find the one that gives back the variant that was heard. */
    private static final int SEED_SEARCH = 4096;

    /** A sound that was heard: where, how, and the entity it follows (-1 when it follows none). */
    record Heard(String soundId, String category, double x, double y, double z, float volume, float pitch, long seed, int followedEntityId)
    {}

    private final List<Heard> heard = new ArrayList<>();
    private boolean listening;
    /** How many sounds the game played that were not taken as the sound of an entity (interface sounds, loops, steps, other categories). */
    private int filtered;

    void start()
    {
        if (!this.listening)
        {
            MinecraftClient.getInstance().getSoundManager().registerListener(this);
            this.listening = true;
        }
    }

    void stop()
    {
        if (this.listening)
        {
            MinecraftClient.getInstance().getSoundManager().unregisterListener(this);
            this.listening = false;
        }

        this.heard.clear();
        this.filtered = 0;
    }

    int filteredCount()
    {
        return this.filtered;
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
    public void onSoundPlayed(SoundInstance sound, WeightedSoundSet set, float range)
    {
        String id = sound.getId().toString();
        String category = sound.getCategory().name();

        /* What a clip of the film plays is not something an entity did */
        if (ClientSoundBridge.isPlaying())
        {
            this.filtered += 1;

            return;
        }

        /* Interface sounds and loops (a minecart) are not what an entity says */
        if (sound.isRelative() || sound.isRepeatable() || !MobSoundFilter.shouldRecord(id) || !MobSoundFilter.isEntityCategory(category))
        {
            this.filtered += 1;

            return;
        }

        int followed = sound instanceof EntityTrackingSoundInstance tracking ? ((EntityTrackingSoundInstanceAccessor) tracking).bbs$getEntity().getId() : -1;

        this.heard.add(new Heard(id, category, sound.getX(), sound.getY(), sound.getZ(), sound.getVolume(), sound.getPitch(), findSeed(set, sound.getSound()), followed));
    }

    /** The first seed that makes the sound set pick the variant that was heard; 0 when none does. */
    private static long findSeed(WeightedSoundSet set, Sound variant)
    {
        if (variant == null)
        {
            return 0L;
        }

        for (long seed = 0L; seed < SEED_SEARCH; seed++)
        {
            if (set.getSound(Random.create(seed)) == variant)
            {
                return seed;
            }
        }

        return 0L;
    }
}
