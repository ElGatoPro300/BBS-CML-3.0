package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.mixin.client.SoundManagerAccessor;
import mchorse.bbs_mod.mixin.client.SoundSystemAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.OggAudioStream;
import net.minecraft.client.sound.Sound;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.client.sound.SoundSystem;
import net.minecraft.client.sound.WeightedSoundSet;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.random.Random;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The rolling sound of the minecarts of a take. The game plays it with a loop that belongs to the cart (and that a take that starts after
 * the cart was made never hears start), so it is not heard as a sound: it is made again from the speed of the cart, with the volume the game
 * gives it, as a clip each time the sound ends.
 */
final class RollingSoundCapture
{
    /** How far, in blocks, the loop the game plays may be from the cart to be the cart's. */
    private static final double MAX_DISTANCE = 1.5D;
    /** The ticks a sound is taken to last when its file cannot be read. */
    private static final int FALLBACK_PERIOD = 80;
    /** The most floats of a file that are counted, so a broken one cannot hold the game. */
    private static final int READ_LIMIT = 1 << 20;

    private final Map<Entity, RollingSoundPlan> plans = new IdentityHashMap<>();
    /** The carts whose loop was heard at the last tick, so the tick it goes quiet at is known. */
    private final Set<Entity> sounding = Collections.newSetFromMap(new IdentityHashMap<>());
    private int period = -1;

    /** Told that the loop of a cart went quiet. */
    interface Ended
    {
        void ended(int entityId, int tick);
    }

    /** @return the ticks the sound of a clip lasts */
    int length()
    {
        return Math.max(RollingSoundPlan.MIN_PERIOD, this.period());
    }

    void clear()
    {
        this.sounding.clear();
        this.plans.clear();
        this.period = -1;
    }

    /** Notes the cart at a tick, and gives the clip to {@code sink} when its sound has to start. */
    void note(Entity entity, int tick, Consumer<RecordedSound> sink, Ended ended)
    {
        if (!(entity instanceof AbstractMinecartEntity cart) || cart.isSilent())
        {
            return;
        }

        RollingSoundPlan plan = this.plans.computeIfAbsent(cart, (key) -> new RollingSoundPlan(this.period()));
        float real = realVolume(cart);
        double speed = cart.getVelocity().horizontalLength();

        /* The loop the game plays for the cart says the volume it is heard at; when it cannot be found, the speed gives the volume the game would */
        float volume = real >= 0F ? plan.stepVolume(tick, real) : plan.step(tick, speed);

        /* The game's loop stops at once when the cart does, so the clips that are still sounding are cut there */
        float heard = real >= 0F ? real : RollingSoundPlan.volumeAt(speed);

        if (heard >= RollingSoundPlan.MIN_VOLUME)
        {
            this.sounding.add(cart);
        }
        else if (this.sounding.remove(cart))
        {
            ended.ended(cart.getId(), tick);
        }

        if (volume > 0F)
        {
            sink.accept(new RecordedSound(cart.getId(), tick, SoundEvents.ENTITY_MINECART_RIDING.getId().toString(), SoundCategory.NEUTRAL.name(),
                cart.getX(), cart.getY(), cart.getZ(), volume, 1F, 0L, true));
        }
    }

    /** The volume of the loop the game is playing for a cart, or a negative number when there is none near it. */
    private static float realVolume(AbstractMinecartEntity cart)
    {
        SoundSystem system = ((SoundManagerAccessor) MinecraftClient.getInstance().getSoundManager()).bbs$getSoundSystem();
        Identifier id = SoundEvents.ENTITY_MINECART_RIDING.getId();
        double nearest = MAX_DISTANCE * MAX_DISTANCE;
        float volume = -1F;

        for (SoundInstance instance : ((SoundSystemAccessor) system).bbs$getSources().keySet())
        {
            if (!instance.isRepeatable() || !instance.getId().equals(id))
            {
                continue;
            }

            double dx = instance.getX() - cart.getX();
            double dy = instance.getY() - cart.getY();
            double dz = instance.getZ() - cart.getZ();
            double distance = dx * dx + dy * dy + dz * dz;

            /* The loop of a cart is at the cart: the nearest one within a block is its own */
            if (distance <= nearest)
            {
                nearest = distance;
                volume = instance.getVolume();
            }
        }

        return volume;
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
                int bytes = 0;
                int byteLimit = READ_LIMIT * 2;

                while (bytes < byteLimit)
                {
                    ByteBuffer buffer = stream.getBuffer(8192);

                    if (buffer.remaining() == 0)
                    {
                        break;
                    }

                    bytes += buffer.remaining();
                }

                int frameSize = stream.getFormat().getFrameSize();

                if (bytes >= byteLimit || bytes == 0 || frameSize <= 0)
                {
                    return FALLBACK_PERIOD;
                }

                double seconds = (bytes / (double) frameSize) / stream.getFormat().getSampleRate();

                return Math.max(RollingSoundPlan.MIN_PERIOD, (int) Math.round(seconds * 20D));
            }
        }
        catch (IOException | RuntimeException exception)
        {
            return FALLBACK_PERIOD;
        }
    }
}
