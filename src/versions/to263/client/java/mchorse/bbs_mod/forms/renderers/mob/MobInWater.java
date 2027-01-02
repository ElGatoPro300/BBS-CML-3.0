package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.mixin.client.EntityWaterAccessor;

import net.minecraft.world.entity.Entity;

import java.util.List;

/** Whether a mob is in the water, which changes how it is drawn. */
final class MobInWater
{
    private MobInWater()
    {}

    static void put(Entity entity, boolean inWater, List<Runnable> restore)
    {
        EntityWaterAccessor water = (EntityWaterAccessor) entity;
        boolean touching = water.bbs$isTouchingWater();

        restore.add(() -> water.bbs$setTouchingWater(touching));
        water.bbs$setTouchingWater(inWater);
    }
}
