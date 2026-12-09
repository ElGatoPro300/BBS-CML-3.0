package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.actions.ClientSoundBridge;
import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.values.ValuePoint;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueLong;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

public final class SoundActionClip extends ActionClip
{
    public final ValueString sound = new ValueString("sound", "minecraft:entity.arrow.shoot");
    public final ValueString category = new ValueString("category", "PLAYERS");
    public final ValuePoint position = new ValuePoint("position", new Point(0D, 0D, 0D));
    public final ValueFloat volume = new ValueFloat("volume", 1F, 0F, 16F);
    public final ValueFloat pitch = new ValueFloat("pitch", 1F, 0F, 4F);
    public final ValueLong seed = new ValueLong("seed", 0L);

    /** What each entity already played at the tick the film is parked on, so a parked playhead does not repeat a sound. */
    private static final Map<IEntity, Played> CLIENT_PLAYED = new WeakHashMap<>();

    private static final class Played
    {
        final Set<SoundActionClip> clips = Collections.newSetFromMap(new IdentityHashMap<>());
    }

    public SoundActionClip()
    {
        this.add(this.sound);
        this.add(this.category);
        this.add(this.position);
        this.add(this.volume);
        this.add(this.pitch);
        this.add(this.seed);
    }

    /**
     * Forgets the clips of the entity that the film left behind, so coming back plays them again. The film asks for the
     * same tick from more than one place and one tick apart in the same frame of the game, so only a move of two ticks
     * or more counts as leaving: otherwise each sound would play twice while the film plays.
     */
    public static void noteClientFilmTick(IEntity entity, int tick)
    {
        Played played = CLIENT_PLAYED.get(entity);

        if (played != null)
        {
            played.clips.removeIf((clip) -> Math.abs(clip.tick.get() - tick) >= 2);
        }
    }

    /** The sound also plays on the client, for the replays the server does not play (the ones that are not actors). */
    @Override
    public boolean isClient()
    {
        return true;
    }

    @Override
    protected void applyClientAction(IEntity entity, Film film, Replay replay, int tick)
    {
        World world = entity.getWorld();
        Identifier id = Identifier.tryParse(this.sound.get());

        /* Actors are played by the server, which plays the sound for everybody */
        if (world == null || !world.isClient() || id == null || replay.actor.get() || replay.fp.get())
        {
            return;
        }

        Played played = CLIENT_PLAYED.computeIfAbsent(entity, (key) -> new Played());

        if (!played.clips.add(this))
        {
            return;
        }

        try
        {
            Point point = this.position.get();

            /* The same seed picks the same variant of the sound as it did when it was recorded */
            ClientSoundBridge.play(world, id, SoundCategory.valueOf(this.category.get()), point.x, point.y, point.z, this.volume.get(), this.pitch.get(), this.seed.get());
        }
        catch (IllegalArgumentException exception)
        {}
    }

    @Override
    public boolean canApplyOnSeek()
    {
        return false;
    }

    @Override
    public void shift(double dx, double dy, double dz)
    {
        Point point = this.position.get();
        this.position.set(new Point(point.x + dx, point.y + dy, point.z + dz));
    }

    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {
        Identifier id = Identifier.tryParse(this.sound.get());

        if (id == null)
        {
            return;
        }

        SoundCategory category;

        try
        {
            category = SoundCategory.valueOf(this.category.get());
        }
        catch (IllegalArgumentException exception)
        {
            return;
        }

        Point point = this.position.get();
        player.getServerWorld().playSound(null, point.x, point.y, point.z, RegistryEntry.of(SoundEvent.of(id)), category, this.volume.get(), this.pitch.get(), this.seed.get());
    }

    @Override
    protected Clip create()
    {
        return new SoundActionClip();
    }
}
