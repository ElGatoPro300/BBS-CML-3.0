package mchorse.bbs_mod.forms.renderers.mob;

import net.minecraft.world.entity.Entity;

import java.util.List;

/** Whether a mob is in the water, which changes how it is drawn. */
final class MobInWater
{
    private MobInWater()
    {}

    static void put(Entity entity, boolean inWater, List<Runnable> restore)
    {
        EntityWaterOverride water = (EntityWaterOverride) entity;
        Boolean previous = water.bbs$getWaterOverride();

        restore.add(() -> water.bbs$setWaterOverride(previous));
        water.bbs$setWaterOverride(inWater);
    }
}
