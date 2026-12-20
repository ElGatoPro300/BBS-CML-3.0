package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.mixin.client.SoundManagerAccessor;
import mchorse.bbs_mod.mixin.client.SoundSystemAccessor;

import net.minecraft.client.MinecraftClient;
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
import java.nio.ByteOrder;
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
    /** The ticks a sound is taken to last when its file cannot be read (the length of the game's own rolling sound, 1.94 s). */
    private static final int FALLBACK_PERIOD = 39;
    /** The most bytes of a file that are read, so a broken one cannot hold the game. */
    private static final int MAX_FILE = 1 << 23;
    private static final byte[] VORBIS_ID = {1, 'v', 'o', 'r', 'b', 'i', 's'};
    private static final byte[] OGG_PAGE = {'O', 'g', 'g', 'S'};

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

    /** The ticks an Ogg Vorbis file lasts: its sample rate is in the first header and its length in the last page, or 0 when it cannot be read. */
    private static int oggTicks(byte[] bytes)
    {
        int id = indexOf(bytes, VORBIS_ID, 0);
        int last = lastIndexOf(bytes, OGG_PAGE);

        if (id < 0 || last < 0 || id + 16 > bytes.length || last + 14 > bytes.length)
        {
            return 0;
        }

        long rate = ByteBuffer.wrap(bytes, id + 12, 4).order(ByteOrder.LITTLE_ENDIAN).getInt() & 0xFFFFFFFFL;
        long samples = ByteBuffer.wrap(bytes, last + 6, 8).order(ByteOrder.LITTLE_ENDIAN).getLong();

        return rate <= 0L || samples <= 0L ? 0 : (int) Math.round(samples * 20D / rate);
    }

    private static int indexOf(byte[] bytes, byte[] pattern, int from)
    {
        for (int i = from; i <= bytes.length - pattern.length; i++)
        {
            if (matches(bytes, pattern, i))
            {
                return i;
            }
        }

        return -1;
    }

    private static int lastIndexOf(byte[] bytes, byte[] pattern)
    {
        for (int i = bytes.length - pattern.length; i >= 0; i--)
        {
            if (matches(bytes, pattern, i))
            {
                return i;
            }
        }

        return -1;
    }

    private static boolean matches(byte[] bytes, byte[] pattern, int at)
    {
        for (int j = 0; j < pattern.length; j++)
        {
            if (bytes[at + j] != pattern[j])
            {
                return false;
            }
        }

        return true;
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

            try (InputStream input = client.getResourceManager().open(Sound.FINDER.toResourcePath(sound.getLocation())))
            {
                byte[] bytes = input.readNBytes(MAX_FILE);
                int ticks = oggTicks(bytes);

                return ticks <= 0 ? FALLBACK_PERIOD : Math.max(RollingSoundPlan.MIN_PERIOD, ticks);
            }
        }
        catch (IOException | RuntimeException exception)
        {
            return FALLBACK_PERIOD;
        }
    }
}
