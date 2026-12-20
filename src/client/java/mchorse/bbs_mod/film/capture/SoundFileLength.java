package mchorse.bbs_mod.film.capture;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.Sound;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** How many ticks the file of a sound lasts, read once from the resources and remembered. */
final class SoundFileLength
{
    /** The most bytes of a file that are read, so a broken one cannot hold the game. */
    private static final int MAX_FILE = 1 << 23;

    private static final Map<Identifier, Integer> CACHE = new HashMap<>();

    private SoundFileLength()
    {}

    /** @return the ticks the sound lasts at its own speed, or 0 when its file cannot be read */
    static int ticks(Sound sound)
    {
        if (sound == null || sound == SoundManager.MISSING_SOUND)
        {
            return 0;
        }

        return CACHE.computeIfAbsent(sound.getLocation(), (id) -> read(sound));
    }

    private static int read(Sound sound)
    {
        try (InputStream input = MinecraftClient.getInstance().getResourceManager().open(Sound.FINDER.toResourcePath(sound.getLocation())))
        {
            return (int) Math.round(OggLength.seconds(input.readNBytes(MAX_FILE)) * 20D);
        }
        catch (IOException | RuntimeException exception)
        {
            return 0;
        }
    }
}
