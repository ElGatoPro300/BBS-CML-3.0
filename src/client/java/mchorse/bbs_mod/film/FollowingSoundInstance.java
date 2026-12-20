package mchorse.bbs_mod.film;

import mchorse.bbs_mod.actions.ClientSoundBridge;
import mchorse.bbs_mod.film.capture.SoundFileLength;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.mixin.client.SoundManagerAccessor;
import mchorse.bbs_mod.mixin.client.SoundSystemAccessor;
import mchorse.bbs_mod.mixin.client.SourceAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.Channel;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.Sound;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.random.Random;

import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;

import java.util.function.BooleanSupplier;

/**
 * A sound that plays once (or in a loop), is cut after a number of ticks if it has one, and goes where an entity of the film goes while it
 * sounds (as the game's own sounds do for the entity that makes them) or stays at its place. It can start in the middle of its file, for a
 * loop that is joined while it plays, and it can be stopped from outside.
 */
public final class FollowingSoundInstance extends MovingSoundInstance implements ClientSoundBridge.Handle
{
    /** The ticks the sound system is waited for to give the sound its source, before the phase is given up. */
    private static final int PHASE_TRIES = 40;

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
    private int age;
    private int tries;
    private boolean phased;

    public FollowingSoundInstance(SoundEvent event, SoundCategory category, IEntity entity, boolean moves, boolean loop, double x, double y, double z, float volume, ClientSoundBridge.VolumeCurve curve, float pitch, Random random, int lifetime, int phase, BooleanSupplier alive)
    {
        super(event, category, random);

        this.entity = entity;
        this.moves = moves;
        this.repeat = loop;
        this.repeatDelay = 0;
        this.curve = curve;
        this.lifetime = lifetime;
        this.phase = phase;
        this.alive = alive;
        this.phased = phase <= 0;
        /* It starts at the volume of its first tick, not at the loudest one: the curve is only asked again from the next tick */
        this.volume = curve == null ? volume : curve.at(0);
        this.pitch = pitch;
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
        this.x = this.entity.getX();
        this.y = this.entity.getY();
        this.z = this.entity.getZ();
    }

    @Override
    public void stop()
    {
        this.setDone();
        MinecraftClient.getInstance().getSoundManager().stop(this);
    }

    @Override
    public boolean isActive()
    {
        return !this.isDone() && MinecraftClient.getInstance().getSoundManager().isPlaying(this);
    }

    /**
     * Puts the sound where it would be in its file if it had been playing since the clip started: the offset of its source, once the sound
     * system has made one. It needs a sound that is not streamed; for the others it starts from the beginning of its file.
     */
    private void applyPhase()
    {
        Sound sound = this.getSound();

        if (sound == null || this.tries++ > PHASE_TRIES)
        {
            this.phased = true;

            return;
        }

        Channel.SourceManager source = ((SoundSystemAccessor) ((SoundManagerAccessor) MinecraftClient.getInstance().getSoundManager()).bbs$getSoundSystem()).bbs$getSources().get(this);

        if (source == null)
        {
            return;
        }

        this.phased = true;

        double seconds = SoundFileLength.secondsOf(sound);

        if (sound.isStreamed() || seconds <= 0D)
        {
            return;
        }

        float offset = (float) ((this.phase * 0.05D * this.pitch) % seconds);

        source.run((handle) -> AL10.alSourcef(((SourceAccessor) handle).bbs$getPointer(), AL11.AL_SEC_OFFSET, offset));
    }

    @Override
    public void tick()
    {
        this.age += 1;

        if (this.alive != null && !this.alive.getAsBoolean() || this.lifetime > 0 && this.age >= this.lifetime)
        {
            this.setDone();

            return;
        }

        if (!this.phased)
        {
            this.applyPhase();
        }

        if (this.curve != null)
        {
            this.volume = this.curve.at(this.age);
        }

        if (this.moves)
        {
            this.follow();
        }
    }
}
