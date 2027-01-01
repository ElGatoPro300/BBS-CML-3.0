package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.mixin.client.SoundManagerAccessor;
import mchorse.bbs_mod.mixin.client.SoundSystemAccessor;
import mchorse.bbs_mod.platform.ClientCalls;
import mchorse.bbs_mod.platform.GameRegistries;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The rolling sound of the minecarts of a take. The game plays it with a loop that belongs to the cart (and that a take that starts after
 * the cart was made never hears start), so it is not heard as a sound: it is made again from the speed of the cart, with the volume the game
 * gives it, as one looping clip for each stretch of rolling.
 */
final class RollingSoundCapture
{
    /** How far, in blocks, the loop the game plays may be from the cart to be the cart's. */
    private static final double MAX_DISTANCE = 1.5D;
    /** The ticks a sound is taken to last when its file cannot be read (the length of the game's own rolling sound, 1.94 s). */
    private static final int FALLBACK_PERIOD = 39;

    private final Map<Entity, RollingSoundPlan> plans = new IdentityHashMap<>();
    /** The carts whose loop was heard at the last tick, so the tick it goes quiet at is known. */
    private final Set<Entity> sounding = Collections.newSetFromMap(new IdentityHashMap<>());
    private int period = -1;

    /** Told that the rolling of a cart ended, at a tick, with the volume the loop had at each tick of the stretch. */
    interface Stretch
    {
        void closed(int entityId, int tick, float[] samples);
    }

    /** @return the ticks the sound of the loop lasts, to give a clip a length until its stretch ends */
    int length()
    {
        return Math.max(RollingSoundPlan.MIN_PERIOD, this.period());
    }

    /** Ends the stretch of each cart that is still rolling at the end of a take. */
    void flush(int tick, Stretch stretch)
    {
        for (Entity cart : this.sounding)
        {
            RollingSoundPlan plan = this.plans.get(cart);

            if (plan != null)
            {
                stretch.closed(cart.getId(), tick, plan.end());
            }
        }

        this.sounding.clear();
    }

    void clear()
    {
        this.sounding.clear();
        this.plans.clear();
        this.period = -1;
    }

    /**
     * Notes the cart at a tick: a stretch of rolling starts when the loop is heard, and gives the clip to {@code sink}; it ends when the loop
     * goes quiet (the game's loop stops at once when the cart does), and {@code stretch} gets the volumes the loop had.
     */
    void note(Entity entity, int tick, Consumer<RecordedSound> sink, Stretch stretch)
    {
        if (!(entity instanceof AbstractMinecart cart) || cart.isSilent())
        {
            return;
        }

        RollingSoundPlan plan = this.plans.computeIfAbsent(cart, (key) -> new RollingSoundPlan());
        float real = realVolume(cart);

        /* The loop the game plays for the cart says the volume it is heard at; when it cannot be found, the speed gives the volume the game would */
        float heard = real >= 0F ? real : RollingSoundPlan.volumeAt(cart.getDeltaMovement().horizontalDistance());

        if (heard >= RollingSoundPlan.MIN_VOLUME)
        {
            if (this.sounding.add(cart))
            {
                plan.begin(tick, heard);
                sink.accept(new RecordedSound(cart.getId(), tick, GameRegistries.id(SoundEvents.MINECART_RIDING).toString(), SoundSource.NEUTRAL.name(),
                    cart.getX(), cart.getY(), cart.getZ(), heard, 1F, 0L, true));
            }
            else
            {
                plan.sample(tick, heard);
            }
        }
        else if (this.sounding.remove(cart))
        {
            stretch.closed(cart.getId(), tick, plan.end());
        }
    }

    /** The volume of the loop the game is playing for a cart, or a negative number when there is none near it. */
    private static float realVolume(AbstractMinecart cart)
    {
        SoundEngine system = ((SoundManagerAccessor) Minecraft.getInstance().getSoundManager()).bbs$getSoundSystem();
        Identifier id = GameRegistries.id(SoundEvents.MINECART_RIDING);
        double nearest = MAX_DISTANCE * MAX_DISTANCE;
        float volume = -1F;

        for (SoundInstance instance : ((SoundSystemAccessor) system).bbs$getSources().keySet())
        {
            if (!instance.isLooping() || !ClientCalls.id(instance).equals(id))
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
            this.period = measure(GameRegistries.id(SoundEvents.MINECART_RIDING));
        }

        return this.period;
    }

    private static int measure(Identifier id)
    {
        try
        {
            Minecraft client = Minecraft.getInstance();
            WeighedSoundEvents set = client.getSoundManager().getSoundEvent(id);
            Sound sound = set == null ? null : set.getSound(RandomSource.create(0L));

            if (sound == null || sound == SoundManager.EMPTY_SOUND)
            {
                return FALLBACK_PERIOD;
            }

            int ticks = SoundFileLength.ticks(sound);

            return ticks <= 0 ? FALLBACK_PERIOD : Math.max(RollingSoundPlan.MIN_PERIOD, ticks);
        }
        catch (RuntimeException exception)
        {
            return FALLBACK_PERIOD;
        }
    }
}
