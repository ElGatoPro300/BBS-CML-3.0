package mchorse.bbs_mod.platform;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OminousItemSpawner;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** What entities are asked and told in another way in each version of the game. */
public final class Entities
{
    private Entities()
    {}

    public static void setStepHeight(LivingEntity entity, float height)
    {
        entity.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(height);
    }

    public static void ignite(Entity entity, int seconds)
    {
        entity.igniteForSeconds(seconds);
    }

    public static float width(EntityDimensions dimensions)
    {
        return dimensions.width();
    }

    public static float height(EntityDimensions dimensions)
    {
        return dimensions.height();
    }

    /** Whether it only stands there to make something else appear. */
    public static boolean isSpawner(Entity entity)
    {
        return entity instanceof OminousItemSpawner;
    }

    public static float eyeHeight(Entity entity, EntityDimensions dimensions)
    {
        return dimensions.eyeHeight();
    }
}
