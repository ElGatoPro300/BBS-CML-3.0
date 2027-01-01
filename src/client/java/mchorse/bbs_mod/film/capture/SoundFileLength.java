package mchorse.bbs_mod.film.capture;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** How many ticks the file of a sound lasts, read once from the resources and remembered. */
public final class SoundFileLength
{
    /** The most bytes of a file that are read, so a broken one cannot hold the game. */
    private static final int MAX_FILE = 1 << 23;

    private static final Map<ResourceLocation, Double> CACHE = new HashMap<>();

    private SoundFileLength()
    {}

    /** @return the ticks the sound lasts at its own speed, or 0 when its file cannot be read */
    public static int ticks(Sound sound)
    {
        return (int) Math.round(secondsOf(sound) * 20D);
    }

    /** @return the seconds the file of a sound lasts at its own speed, or 0 when it cannot be read */
    public static double secondsOf(Sound sound)
    {
        if (sound == null || sound == SoundManager.EMPTY_SOUND)
        {
            return 0D;
        }

        return CACHE.computeIfAbsent(sound.getPath(), (id) -> read(sound));
    }

    /** @return the ticks a sound event lasts with the variant a seed picks, at a pitch, or 0 when it is not known */
    public static int ticksOf(ResourceLocation id, long seed, float pitch)
    {
        WeighedSoundEvents set = Minecraft.getInstance().getSoundManager().getSoundEvent(id);
        Sound sound = set == null ? null : set.getSound(RandomSource.create(seed));

        return (int) Math.round(ticks(sound) / Math.max(0.01D, pitch));
    }

    private static double read(Sound sound)
    {
        try (InputStream input = Minecraft.getInstance().getResourceManager().open(Sound.SOUND_LISTER.idToFile(sound.getPath())))
        {
            return OggLength.seconds(input.readNBytes(MAX_FILE));
        }
        catch (IOException | RuntimeException exception)
        {
            return 0D;
        }
    }
}
