package mchorse.bbs_mod.film;

import mchorse.bbs_mod.actions.ClientSoundBridge;
import mchorse.bbs_mod.forms.entities.IEntity;

import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.random.Random;

/** A sound that plays once, is cut after a number of ticks if it has one, and goes where an entity of the film goes while it sounds (as the game's own sounds do for the entity that makes them) or stays at its place. */
public final class FollowingSoundInstance extends MovingSoundInstance
{
    private final IEntity entity;
    /** The ticks it sounds for before it is cut, or 0 to let it end with its file. */
    private final int lifetime;
    /** Whether it goes where the entity goes, and not only where it was at the start. */
    private final boolean moves;
    /** What the volume is at each tick of the sound, or null when it stays as it started. */
    private final ClientSoundBridge.VolumeCurve curve;
    private int age;

    public FollowingSoundInstance(SoundEvent event, SoundCategory category, IEntity entity, boolean moves, boolean loop, double x, double y, double z, float volume, ClientSoundBridge.VolumeCurve curve, float pitch, Random random, int lifetime)
    {
        super(event, category, random);

        this.entity = entity;
        this.moves = moves;
        this.repeat = loop;
        this.repeatDelay = 0;
        this.curve = curve;
        this.lifetime = lifetime;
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
    public void tick()
    {
        this.age += 1;

        if (this.lifetime > 0 && this.age >= this.lifetime)
        {
            this.setDone();

            return;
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
