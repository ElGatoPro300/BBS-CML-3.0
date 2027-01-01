package mchorse.bbs_mod.platform;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;

/** What entities are asked and told in another way in each version of the game. */
public final class Entities
{
    private Entities()
    {}

    public static void setStepHeight(LivingEntity entity, float height)
    {
        entity.setMaxUpStep(height);
    }

    public static void ignite(Entity entity, int seconds)
    {
        entity.setSecondsOnFire(seconds);
    }

    public static float width(EntityDimensions dimensions)
    {
        return dimensions.width;
    }

    public static float height(EntityDimensions dimensions)
    {
        return dimensions.height;
    }

    /** Whether it only stands there to make something else appear, which nothing does in this version. */
    public static boolean isSpawner(Entity entity)
    {
        return false;
    }

    public static float eyeHeight(Entity entity, EntityDimensions dimensions)
    {
        return entity.getEyeHeight(Pose.STANDING);
    }
}
