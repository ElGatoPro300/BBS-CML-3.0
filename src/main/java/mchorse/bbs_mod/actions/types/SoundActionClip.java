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
import mchorse.bbs_mod.platform.GameRegistries;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.settings.values.numeric.ValueLong;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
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
    /** Where the sound is from the form that it follows (with {@link #follow}), in blocks; the position is the place of a sound that does not follow. Nothing when the data has none. */
    public final ValuePoint followOffset = new ValuePoint("follow_offset", new Point(0D, 0D, 0D));
    /**
     * Ticks of its file the sound has already played at the start of the clip (as the offset of the Audio clip): the sound starts that far into
     * its file. A negative one holds the sound back that long inside the clip. Trimming or splitting the clip keeps the phase through it.
     */
    public final ValueInt offset = new ValueInt("offset", 0, Integer.MIN_VALUE, Integer.MAX_VALUE);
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
        this.add(this.followOffset);
        this.add(this.offset);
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

    /** What a looping clip keeps for the sound it has started for an entity. */
    private static final class Running
    {
        ClientSoundBridge.Handle handle;
        /** The film tick of the last time the clip was asked and the one it was paused at, to see that the playhead jumped. */
        int lastTick;
        int pausedTick;
        boolean paused;
        /** When it started (nanoseconds). */
        long startedAt;
        /** What the sound was started with (see {@link SoundActionClip#signature}): when it changes the sound is started again. */
        String signature;
        /** The last time the clip asked for it, so a film that stopped asking lets it go. */
        long seen;
    }

    /** The looping sounds that sound now, for each entity. */
    private static final Map<IEntity, Map<SoundActionClip, Running>> RUNNING = new WeakHashMap<>();
    /** How long a looping sound goes on without the film asking for it. */
    private static final long KEEP_NANOS = 1_000_000_000L;
    /** How long it is given to start before a sound that does not sound is taken to have failed. */
    private static final long START_NANOS = 500_000_000L;
    /** How far, in ticks, the playhead may move from one tick to the next before the sound is started again at the new place. */
    private static final int DRIFT_TICKS = 10;
    /** How far, in ticks, from where it was paused the playhead may be for the sound to go on instead of starting again. */
    private static final int RESUME_TICKS = 3;

    /**
     * Stops the sounds that a clip is playing over its ticks when the clip is not one of the clips of the film at this tick: the playhead left
     * it, or an undo or a redo put another object in its place (the sound would go on with what the old one said).
     */
    public static void releaseOutside(IEntity entity, List<Clip> active)
    {
        Map<SoundActionClip, Running> running = RUNNING.get(entity);

        if (running == null || running.isEmpty())
        {
            return;
        }

        running.entrySet().removeIf((entry) ->
        {
            for (Clip clip : active)
            {
                if (clip == entry.getKey())
                {
                    return false;
                }
            }

            entry.getValue().handle.stopPlaying();

            return true;
        });
    }

    /** The sound also plays on the client, for the replays the server does not play (the ones that are not actors). */
    @Override
    public boolean isClient()
    {
        return true;
    }

    @Override
    public boolean spansClip()
    {
        /* A clip of one tick has nothing to pause or to join in the middle: it plays its sound once, at its start */
        return this.loop.get() || this.duration.get() > 1;
    }

    @Override
    public void shiftLeft(int tick, boolean direct)
    {
        super.shiftLeft(tick, direct);

        int offset = this.offset.get() - (this.tick.get() - tick);

        if (direct)
        {
            this.offset.setDirect(offset);
        }
        else
        {
            this.offset.set(offset);
        }
    }

    @Override
    protected void breakDownClip(Clip original, int offset)
    {
        super.breakDownClip(original, offset);

        this.offset.set(this.offset.get() + offset);
    }

    /**
     * A looping clip is a function of the tick of the film and of whether it plays: while it plays the sound sounds in the phase of that
     * tick (started in the middle if the playback began inside the clip, or the playhead jumped); when it is parked, paused or dragged it
     * is silent, and when it plays again the sound goes on in phase.
     */
    @Override
    protected void applyClientSpan(IEntity entity, Film film, Replay replay, int tick, boolean playing)
    {
        Level world = entity.getWorld();
        ResourceLocation id = ResourceLocation.tryParse(this.sound.get());

        if (world == null || !world.isClientSide() || id == null || replay.actor.get() || replay.fp.get())
        {
            return;
        }

        Map<SoundActionClip, Running> running = RUNNING.computeIfAbsent(entity, (key) -> new IdentityHashMap<>());
        Running state = running.get(this);
        long now = System.nanoTime();

        /* The sound, its pitch or the other things a sound is started with were edited while it was sounding or held: it is started again */
        if (state != null && !state.signature.equals(this.signature()))
        {
            state.handle.stopPlaying();
            running.remove(this);

            state = null;
        }

        if (state != null)
        {
            state.seen = now;

            if (state.paused)
            {
                /* Parked, paused or dragged: it stays held where it was */
                if (!playing)
                {
                    return;
                }

                if (Math.abs(tick - state.pausedTick) <= RESUME_TICKS && state.handle.isActive())
                {
                    state.handle.resume();

                    state.paused = false;
                    state.lastTick = tick;

                    return;
                }

                state.handle.stopPlaying();
                running.remove(this);

                state = null;
            }
            else if (!playing)
            {
                state.handle.pause();

                state.paused = true;
                state.pausedTick = tick;

                return;
            }
            else
            {
                boolean jumped = Math.abs(tick - state.lastTick) > DRIFT_TICKS;
                boolean failed = !state.handle.isActive() && now - state.startedAt > START_NANOS;

                state.lastTick = tick;

                if (jumped || failed && this.loop.get())
                {
                    state.handle.stopPlaying();
                    running.remove(this);

                    state = null;
                }
                else
                {
                    /* It sounds, or it is a sound that is not a loop and has ended: it is not started again until the film is paused or the playhead jumps */
                    return;
                }
            }
        }

        if (!playing)
        {
            return;
        }

        int relative = tick - this.tick.get();

        /* A negative offset holds the sound back: it starts when the clip has gone on for that long */
        if (relative + this.offset.get() < 0)
        {
            return;
        }

        Running next = new Running();
        Point point = this.position.get();

        next.signature = this.signature();
        next.lastTick = tick;
        next.startedAt = now;
        next.seen = now;

        try
        {
            /* The clip cuts the sound at its end when it is asked to (a loop always is); otherwise the sound ends with its file */
            int length = this.duration.get();
            boolean cut = this.loop.get() || this.fit.get() || this.follow.get() || id.equals(GameRegistries.id(SoundEvents.MINECART_RIDING));

            next.handle = ClientSoundBridge.follow(world, id, SoundSource.valueOf(this.category.get()), entity, this.follow.get(), this.loop.get(), this.originX(point), this.originY(point), this.originZ(point),
                this.volume.get(), this.volumeCurve(relative), this.pitch.get(), this.seed.get(), cut ? Math.max(1, length - relative) : 0, relative + this.offset.get(),
                () -> System.nanoTime() - next.seen < KEEP_NANOS);
        }
        catch (IllegalArgumentException exception)
        {
            return;
        }

        if (next.handle != null)
        {
            running.put(this, next);
        }
    }

    @Override
    protected void applyClientAction(IEntity entity, Film film, Replay replay, int tick)
    {
        /* A clip that is a loop or lasts more than a tick is played over all its ticks (applyClientSpan) */
        if (this.spansClip())
        {
            return;
        }

        Level world = entity.getWorld();
        ResourceLocation id = ResourceLocation.tryParse(this.sound.get());

        /* Actors are played by the server, which plays the sound for everybody */
        if (world == null || !world.isClientSide() || id == null || replay.actor.get() || replay.fp.get())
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
            boolean legacy = id.equals(GameRegistries.id(SoundEvents.MINECART_RIDING));
            int length = this.duration.get();
            boolean fitted = this.fit.get() && (length > 1 || !BBSSettings.recordingSoundOneTickWhole.get());
            /* A loop never ends by itself, so the clip always cuts it, even a clip of one tick */
            int lifetime = this.loop.get() || fitted || length > 1 && (this.follow.get() || legacy) ? length : 0;

            /* The same seed picks the same variant of the sound as it did when it was recorded */
            ClientSoundBridge.VolumeCurve curve = this.volumeCurve(0);

            /* A clip of one tick that has an offset starts its sound that far into the file (a negative one has no room to hold it back there) */
            int phase = Math.max(0, this.offset.get());

            if (lifetime > 0 || this.follow.get() || curve != null || this.loop.get() || phase > 0)
            {
                ClientSoundBridge.follow(world, id, SoundSource.valueOf(this.category.get()), entity, this.follow.get(), this.loop.get(), this.originX(point), this.originY(point), this.originZ(point), this.volume.get(), curve, this.pitch.get(), this.seed.get(), lifetime, phase, null);
            }
            else
            {
                ClientSoundBridge.play(world, id, SoundSource.valueOf(this.category.get()), point.x, point.y, point.z, this.volume.get(), this.pitch.get(), this.seed.get());
            }
        }
        catch (IllegalArgumentException exception)
        {}
    }

    /* What the sound is given as its x, y and z: the offset from the form when it follows one, and the place when it does not. */
    private double originX(Point point)
    {
        return this.follow.get() ? this.followOffset.get().x : point.x;
    }

    private double originY(Point point)
    {
        return this.follow.get() ? this.followOffset.get().y : point.y;
    }

    private double originZ(Point point)
    {
        return this.follow.get() ? this.followOffset.get().z : point.z;
    }

    /** What a sound that plays over the clip is started with and cannot be changed afterwards (the volume and its curve are read while it sounds). */
    private String signature()
    {
        Point point = this.position.get();

        return this.sound.get() + "|" + this.category.get() + "|" + this.seed.get() + "|" + this.pitch.get() + "|" + this.loop.get() + "|" + this.follow.get()
            + "|" + this.fit.get() + "|" + this.offset.get() + "|" + this.followOffset.get().x + "|" + this.followOffset.get().y + "|" + this.followOffset.get().z + "|" + point.x + "|" + point.y + "|" + point.z;
    }

    /** @return the volume along the clip, for a sound that starts {@code startTick} ticks into it, when it is animated and its track has keyframes (only a sound the clip holds can change its volume), or null */
    private ClientSoundBridge.VolumeCurve volumeCurve(int startTick)
    {
        if (!this.animateVolume.get() || this.volumeTrack.isEmpty())
        {
            return null;
        }

        return (age) -> this.volume.get() * HudProperty.sampleTrack(this.volumeTrack, 1D, startTick + age, true, false).floatValue();
    }

    /** Whether the same sound of the same replay was played in this tick or the one before, by another entity of the film. */
    private boolean heardJustNow(Level world, Replay replay, ResourceLocation id)
    {
        long time = world.getGameTime();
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

        ResourceLocation id = ResourceLocation.tryParse(this.sound.get());

        if (id == null)
        {
            return;
        }

        SoundSource category;

        try
        {
            category = SoundSource.valueOf(this.category.get());
        }
        catch (IllegalArgumentException exception)
        {
            return;
        }

        Point point = this.position.get();
        double x = this.follow.get() ? actor.getX() + this.followOffset.get().x : point.x;
        double y = this.follow.get() ? actor.getY() + this.followOffset.get().y : point.y;
        double z = this.follow.get() ? actor.getZ() + this.followOffset.get().z : point.z;

        player.serverLevel().playSeededSound(null, x, y, z, Holder.direct(SoundEvent.createVariableRangeEvent(id)), category, this.volume.get(), this.pitch.get(), this.seed.get());
    }

    @Override
    protected Clip create()
    {
        return new SoundActionClip();
    }
}
