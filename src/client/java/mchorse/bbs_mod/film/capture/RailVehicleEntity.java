package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.forms.entities.MCEntity;

import net.minecraft.entity.Entity;

/** A minecart as the capture reads it: the turn it is drawn with on its rail instead of the one its entity holds. */
final class RailVehicleEntity extends MCEntity
{
    private final float yaw;
    private final float pitch;

    RailVehicleEntity(Entity entity, float yaw, float pitch)
    {
        super(entity);

        this.yaw = yaw;
        this.pitch = pitch;
    }

    @Override
    public float getYaw()
    {
        return this.yaw;
    }

    @Override
    public float getHeadYaw()
    {
        return this.yaw;
    }

    @Override
    public float getBodyYaw()
    {
        return this.yaw;
    }

    @Override
    public float getPitch()
    {
        return this.pitch;
    }
}
