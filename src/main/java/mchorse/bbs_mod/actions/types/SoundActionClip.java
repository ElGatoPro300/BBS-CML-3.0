package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.ClientSoundBridge;
import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.camera.clips.hud.HudProperty;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.values.ValuePoint;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueLong;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

import java.util.Collections;
import java.util.HashMap;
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
    /**
     * Whether the sound goes where the entity of the replay goes while it sounds, and not only where it was at the start (a minecart that
     * rolls). Such a sound is cut when the clip ends if the clip lasts more than a tick; a clip of one tick lets it end with its file.
     */
    public final ValueBoolean follow = new ValueBoolean("follow", false);
    /**
     * Whether the sound is cut when the clip ends, whatever its length (the setting of one-tick clips can let a clip of one tick end with its
     * file). Off when the data has no value, so a film made before the option plays as it did; a new clip takes it from the setting.
     */
    public final ValueBoolean fit = new ValueBoolean("fit", false);
    /** Whether the sound starts again as soon as its file ends, until the clip ends and cuts it. Off when the data has no value. */
    public final ValueBoolean loop = new ValueBoolean("loop", false);
    /** Keyframes of a factor for the volume along the clip (in ticks from its start); the volume is multiplied by it while the clip is animated. */
    public final KeyframeChannel<Double> volumeTrack = new KeyframeChannel<>("volume_track", KeyframeFactories.DOUBLE);
    /** Whether the volume follows its track. Off at first, so a clip has one volume for all of it unless it is animated. */
    public final ValueBoolean animateVolume = new ValueBoolean("animate_volume", false);

    /** What each entity already played at the tick the film is parked on, so a parked playhead does not repeat a sound. */
    private static final Map<IEntity, Played> CLIENT_PLAYED = new WeakHashMap<>();

    /**
     * When each sound of each replay was last played here. Two controllers of the same film (the editor and a playing one)
     * have their own entities, so the sets above cannot tell that both are about to play the same sound.
     */
    private static final Map<String, Long> RECENT = new HashMap<>();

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
        this.add(this.follow);
        this.add(this.fit);
        this.add(this.loop);
        this.add(this.volumeTrack);
        this.add(this.animateVolume);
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

        if (!played.clips.add(this) || this.heardJustNow(world, replay, id))
        {
            return;
        }

        try
        {
            Point point = this.position.get();

            /* The rolling of a cart recorded before the options existed has a length and neither of them: it is cut at its length too, or it sounds to the end of its file */
            boolean legacy = id.equals(SoundEvents.ENTITY_MINECART_RIDING.getId());
            int length = this.duration.get();
            boolean fitted = this.fit.get() && (length > 1 || !BBSSettings.recordingSoundOneTickWhole.get());
            /* A loop never ends by itself, so the clip always cuts it, even a clip of one tick */
            int lifetime = this.loop.get() || fitted || length > 1 && (this.follow.get() || legacy) ? length : 0;

            /* The same seed picks the same variant of the sound as it did when it was recorded */
            ClientSoundBridge.VolumeCurve curve = this.volumeCurve();

            if (lifetime > 0 || this.follow.get() || curve != null || this.loop.get())
            {
                ClientSoundBridge.follow(world, id, SoundCategory.valueOf(this.category.get()), entity, this.follow.get(), this.loop.get(), point.x, point.y, point.z, this.volume.get(), curve, this.pitch.get(), this.seed.get(), lifetime);
            }
            else
            {
                ClientSoundBridge.play(world, id, SoundCategory.valueOf(this.category.get()), point.x, point.y, point.z, this.volume.get(), this.pitch.get(), this.seed.get());
            }
        }
        catch (IllegalArgumentException exception)
        {}
    }

    /** @return the volume along the clip when it is animated and its track has keyframes (only a sound the clip holds can change its volume), or null */
    private ClientSoundBridge.VolumeCurve volumeCurve()
    {
        if (!this.animateVolume.get() || this.volumeTrack.isEmpty())
        {
            return null;
        }

        return (age) -> this.volume.get() * HudProperty.sampleTrack(this.volumeTrack, 1D, age, true, false).floatValue();
    }

    /** Whether the same sound of the same replay was played in this tick or the one before, by another entity of the film. */
    private boolean heardJustNow(World world, Replay replay, Identifier id)
    {
        long time = world.getTime();
        String key = replay.getId() + "|" + this.tick.get() + "|" + id + "|" + this.seed.get();
        Long last = RECENT.put(key, time);

        if (RECENT.size() > 512)
        {
            RECENT.clear();
        }

        return last != null && Math.abs(time - last) <= 1L;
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
        /* The clients play the replays that are not actors (applyClientAction): the server playing them too would be heard twice */
        if (!replay.actor.get() && !replay.fp.get())
        {
            return;
        }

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
