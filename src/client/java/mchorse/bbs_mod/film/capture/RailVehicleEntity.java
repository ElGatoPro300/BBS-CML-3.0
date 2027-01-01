package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.forms.entities.MCEntity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * A minecart as the capture reads it: the turn it is drawn with on its rail instead of the one its entity holds, and the place it is drawn
 * at, which is the one put on its rail (the renderer of the game moves a cart onto the rail it is on, so the smoothing of the client does
 * not show as a cart that cuts a curve and slides on after it).
 */
final class RailVehicleEntity extends MCEntity
{
    private final float yaw;
    private final float pitch;
    /** The place on the rail, or {@code null} to keep the place of the entity. */
    private final Vec3 position;

    RailVehicleEntity(Entity entity, float yaw, float pitch, Vec3 position)
    {
        super(entity);

        this.yaw = yaw;
        this.pitch = pitch;
        this.position = position;
    }

    @Override
    public double getX()
    {
        return this.position == null ? super.getX() : this.position.x;
    }

    @Override
    public double getY()
    {
        return this.position == null ? super.getY() : this.position.y;
    }

    @Override
    public double getZ()
    {
        return this.position == null ? super.getZ() : this.position.z;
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
