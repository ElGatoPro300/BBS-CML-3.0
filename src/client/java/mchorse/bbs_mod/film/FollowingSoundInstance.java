package mchorse.bbs_mod.film;

import mchorse.bbs_mod.actions.ClientSoundBridge;
import mchorse.bbs_mod.film.capture.SoundFileLength;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.mixin.client.SoundManagerAccessor;
import mchorse.bbs_mod.mixin.client.SoundSystemAccessor;
import mchorse.bbs_mod.mixin.client.SourceAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;

import java.util.function.BooleanSupplier;

/**
 * A sound that plays once (or in a loop), is cut after a number of ticks if it has one, and goes where an entity of the film goes while it
 * sounds (as the game's own sounds do for the entity that makes them) or stays at its place. It can start in the middle of its file, for a
 * loop that is joined while it plays, and it can be stopped from outside.
 */
public final class FollowingSoundInstance extends AbstractSoundInstance implements TickableSoundInstance, ClientSoundBridge.Handle
{
    /** The ticks the sound system is waited for to give the sound its source, before the phase is given up. */
    private static final int PHASE_TRIES = 40;
    /** A volume nobody hears: the sound system does not start a sound whose volume is exactly zero. */
    private static final float SILENT = 1.0E-4F;
    /** The ticks a stop is asked again for. */
    private static final int STOP_TICKS = 10;

    private final IEntity entity;
    /** The ticks it sounds for before it is cut, or 0 to let it end with its file. */
    private final int lifetime;
    /** Whether it goes where the entity goes, and not only where it was at the start. */
    private final boolean moves;
    /** What the volume is at each tick of the sound, or null when it stays as it started. */
    private final ClientSoundBridge.VolumeCurve curve;
    /** The ticks of its file that are taken to have played already when it starts. */
    private final int phase;
    /** Asked every tick: the sound is cut when it says no. */
    private final BooleanSupplier alive;
    /** The volume it has when the curve says nothing (the one it was built with). */
    private final float startVolume;
    /** Where it is from the entity it follows (nothing when it was given no offset). */
    private final double offsetX;
    private final double offsetY;
    private final double offsetZ;
    private int age;
    private int tries;
    private boolean phased;
    /** Set on the sound thread once the offset reached a source that was playing. */
    private volatile boolean offsetApplied;
    /** A stop was asked for: it is asked again every tick until the sound system has really stopped it. */
    private boolean stopping;
    private int stopTicks;
    /** A pause was asked for; the age and the lifetime of the sound do not advance meanwhile. */
    private volatile boolean paused;
    /** Set on the sound thread once the source was really paused. */
    private volatile boolean pauseApplied;
    private boolean stopped;

    public FollowingSoundInstance(SoundEvent event, SoundSource category, IEntity entity, boolean moves, boolean loop, double x, double y, double z, float volume, ClientSoundBridge.VolumeCurve curve, float pitch, RandomSource random, int lifetime, int phase, BooleanSupplier alive)
    {
        super(event, category, random);

        this.entity = entity;
        this.moves = moves;
        this.looping = loop;
        this.delay = 0;
        this.curve = curve;
        this.lifetime = lifetime;
        this.phase = phase;
        this.alive = alive;
        this.phased = phase <= 0;
        /* It starts at the volume of its first tick, not at the loudest one: the curve is only asked again from the next tick */
        this.startVolume = curve == null ? volume : curve.at(0);
        /* A sound that starts in the middle is silent until its source is playing and has been moved, or its beginning would be heard */
        this.volume = this.phased ? this.startVolume : SILENT;
        this.pitch = pitch;
        this.offsetX = moves ? x : 0D;
        this.offsetY = moves ? y : 0D;
        this.offsetZ = moves ? z : 0D;
        this.x = x;
        this.y = y;
        this.z = z;

        if (moves)
        {
            this.follow();
        }
    }

    private void follow()
    {
        this.x = this.entity.getX() + this.offsetX;
        this.y = this.entity.getY() + this.offsetY;
        this.z = this.entity.getZ() + this.offsetZ;
    }

    /**
     * A sound whose file the game had not loaded yet is started by the sound system when the load ends, which can be after a stop asked for
     * right away: so the sound is silenced and the stop is asked again every tick for a few ticks, instead of finishing the sound at once.
     */
    @Override
    public boolean isStopped()
    {
        return this.stopped;
    }

    private void setDone()
    {
        this.stopped = true;
        this.looping = false;
    }

    @Override
    public void stopPlaying()
    {
        this.stopping = true;
        this.volume = 0F;
        Minecraft.getInstance().getSoundManager().stop(this);
    }

    /**
     * Pauses the source of the sound, so it goes on from the same place when it is resumed, whatever the kind of sound it is (no offset is
     * worked out). A source that is not playing yet (its file is still loading) is paused when it starts: it is tried again every tick.
     */
    @Override
    public void pause()
    {
        this.paused = true;
        this.pauseApplied = false;
        /* Silent as well as held: the game resumes every held sound when a screen closes, and this one must not be heard then */
        this.volume = 0F;
        this.applyPause();
    }

    @Override
    public void resume()
    {
        boolean applied = this.pauseApplied;

        this.paused = false;
        this.pauseApplied = false;
        this.volume = this.curve != null ? this.curve.at(this.age) : this.startVolume;

        ChannelAccess.ChannelHandle source = this.source();

        if (applied && source != null)
        {
            source.execute((handle) -> AL10.alSourcePlay(((SourceAccessor) handle).bbs$getPointer()));
        }
    }

    private ChannelAccess.ChannelHandle source()
    {
        return ((SoundSystemAccessor) ((SoundManagerAccessor) Minecraft.getInstance().getSoundManager()).bbs$getSoundSystem()).bbs$getSources().get(this);
    }

    private void applyPause()
    {
        ChannelAccess.ChannelHandle source = this.source();

        if (source == null)
        {
            return;
        }

        source.execute((handle) ->
        {
            int pointer = ((SourceAccessor) handle).bbs$getPointer();

            if (this.paused && AL10.alGetSourcei(pointer, AL10.AL_SOURCE_STATE) == AL10.AL_PLAYING)
            {
                AL10.alSourcePause(pointer);
                this.pauseApplied = true;
            }
        });
    }

    @Override
    public boolean isActive()
    {
        if (this.paused)
        {
            return !this.stopping && !this.isStopped();
        }

        return !this.stopping && !this.isStopped() && Minecraft.getInstance().getSoundManager().isActive(this);
    }

    /**
     * The seconds of its file a sound that is streamed (a music disc) has to skip to start where the loop is, which the loader of the stream
     * asks for while the sound system starts it; 0 for a sound that is not streamed (see {@link #applyPhase}) or that starts at the beginning.
     */
    public double streamSkipSeconds()
    {
        Sound sound = this.getSound();

        if (this.phase <= 0 || sound == null || !sound.shouldStream())
        {
            return 0D;
        }

        double seconds = SoundFileLength.secondsOf(sound);
        double played = this.phase * 0.05D * this.pitch;

        return seconds > 0D && this.looping ? played % seconds : played;
    }

    /**
     * Puts the sound where it would be in its file if it had been playing since the clip started: the offset of its source, once the sound
     * system has made one. It needs a sound that is not streamed; for the others it starts from the beginning of its file.
     */
    private void applyPhase()
    {
        if (this.offsetApplied)
        {
            this.phased = true;

            return;
        }

        Sound sound = this.getSound();

        /* The sound system has not given the sound its source yet: it is waited for, for a while */
        if (this.tries++ > PHASE_TRIES)
        {
            this.phased = true;

            return;
        }

        if (sound == null)
        {
            return;
        }

        ChannelAccess.ChannelHandle source = ((SoundSystemAccessor) ((SoundManagerAccessor) Minecraft.getInstance().getSoundManager()).bbs$getSoundSystem()).bbs$getSources().get(this);

        if (source == null)
        {
            return;
        }

        double seconds = SoundFileLength.secondsOf(sound);

        if (sound.shouldStream() || seconds <= 0D)
        {
            /* A streamed sound was already given its start by the loader of its stream */
            this.phased = true;

            return;
        }

        double played = this.phase * 0.05D * this.pitch;

        /* A sound that is not a loop and has already ended where the clip is joined is not heard */
        if (!this.looping && played >= seconds)
        {
            this.phased = true;
            this.stopPlaying();

            return;
        }

        float offset = (float) (played % seconds);

        /* The source only has its sound once the game has loaded the file, and the offset is lost before that: it is tried again until it is playing */
        source.execute((handle) ->
        {
            int pointer = ((SourceAccessor) handle).bbs$getPointer();

            if (AL10.alGetSourcei(pointer, AL10.AL_SOURCE_STATE) == AL10.AL_PLAYING)
            {
                AL10.alSourcef(pointer, AL11.AL_SEC_OFFSET, offset);
                this.offsetApplied = true;
            }
        });
    }

    @Override
    public void tick()
    {
        if (this.paused && !this.stopping)
        {
            /* Nobody asks for it any more (the film was left): it is stopped now, not left held */
            if (this.alive != null && !this.alive.getAsBoolean())
            {
                this.stopPlaying();

                return;
            }

            /* Held again every tick: the game resumes the held sounds when a screen closes */
            this.volume = 0F;
            this.applyPause();

            return;
        }

        this.age += 1;

        if (this.stopping)
        {
            this.volume = 0F;
            Minecraft.getInstance().getSoundManager().stop(this);

            if (++this.stopTicks >= STOP_TICKS)
            {
                this.setDone();
            }

            return;
        }

        if (this.alive != null && !this.alive.getAsBoolean() || this.lifetime > 0 && this.age >= this.lifetime)
        {
            this.setDone();

            return;
        }

        if (!this.phased)
        {
            this.applyPhase();
        }

        float target = this.curve != null ? this.curve.at(this.age) : this.startVolume;

        this.volume = this.phased ? target : SILENT;

        if (this.moves)
        {
            this.follow();
        }
    }
}
