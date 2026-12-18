package mchorse.bbs_mod.film.capture;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.OggAudioStream;
import net.minecraft.client.sound.Sound;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.client.sound.WeightedSoundSet;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.random.Random;

import java.io.IOException;
import java.io.InputStream;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The rolling sound of the minecarts of a take. The game plays it with a loop that belongs to the cart (and that a take that starts after
 * the cart was made never hears start), so it is not heard as a sound: it is made again from the speed of the cart, with the volume the game
 * gives it, as a clip each time the sound ends.
 */
final class RollingSoundCapture
{
    /** The ticks a sound is taken to last when its file cannot be read. */
    private static final int FALLBACK_PERIOD = 80;
    /** The most floats of a file that are counted, so a broken one cannot hold the game. */
    private static final int READ_LIMIT = 1 << 20;

    private final Map<Entity, RollingSoundPlan> plans = new IdentityHashMap<>();
    private int period = -1;

    void clear()
    {
        this.plans.clear();
        this.period = -1;
    }

    /** Notes the cart at a tick, and gives the clip to {@code sink} when its sound has to start. */
    void note(Entity entity, int tick, Consumer<RecordedSound> sink)
    {
        if (!(entity instanceof AbstractMinecartEntity cart) || cart.isSilent())
        {
            return;
        }

        RollingSoundPlan plan = this.plans.computeIfAbsent(cart, (key) -> new RollingSoundPlan(this.period()));
        float volume = plan.step(tick, cart.getVelocity().horizontalLength());

        if (volume > 0F)
        {
            sink.accept(new RecordedSound(cart.getId(), tick, SoundEvents.ENTITY_MINECART_RIDING.getId().toString(), SoundCategory.NEUTRAL.name(),
                cart.getX(), cart.getY(), cart.getZ(), volume, 1F, 0L));
        }
    }

    /** How many ticks the rolling sound lasts, read from its file the first time. */
    private int period()
    {
        if (this.period < 0)
        {
            this.period = measure(SoundEvents.ENTITY_MINECART_RIDING.getId());
        }

        return this.period;
    }

    private static int measure(Identifier id)
    {
        try
        {
            MinecraftClient client = MinecraftClient.getInstance();
            WeightedSoundSet set = client.getSoundManager().get(id);
            Sound sound = set == null ? null : set.getSound(Random.create(0L));

            if (sound == null || sound == SoundManager.MISSING_SOUND)
            {
                return FALLBACK_PERIOD;
            }

            try (InputStream input = client.getResourceManager().open(Sound.FINDER.toResourcePath(sound.getLocation())); OggAudioStream stream = new OggAudioStream(input))
            {
                int[] floats = {0};

                while (stream.read((value) -> floats[0] += 1) && floats[0] < READ_LIMIT)
                {}

                if (floats[0] >= READ_LIMIT || floats[0] == 0)
                {
                    return FALLBACK_PERIOD;
                }

                double seconds = floats[0] / (double) (stream.getFormat().getChannels() * stream.getFormat().getSampleRate());

                return Math.max(RollingSoundPlan.MIN_PERIOD, (int) Math.round(seconds * 20D));
            }
        }
        catch (IOException | RuntimeException exception)
        {
            return FALLBACK_PERIOD;
        }
    }
}
