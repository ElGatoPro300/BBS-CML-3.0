package mchorse.bbs_mod.film;

import mchorse.bbs_mod.forms.entities.IEntity;

import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.random.Random;

/** A sound that plays once and goes where an entity of the film goes while it sounds, as the game's own sounds do for the entity that makes them. */
public final class FollowingSoundInstance extends MovingSoundInstance
{
    private final IEntity entity;

    public FollowingSoundInstance(SoundEvent event, SoundCategory category, IEntity entity, float volume, float pitch, Random random)
    {
        super(event, category, random);

        this.entity = entity;
        this.volume = volume;
        this.pitch = pitch;
        this.follow();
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
        this.follow();
    }
}
