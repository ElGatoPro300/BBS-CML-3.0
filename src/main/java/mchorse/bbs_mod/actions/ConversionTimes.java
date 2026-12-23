package mchorse.bbs_mod.actions;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.frog.Tadpole;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;

/**
 * The time a mob has left to turn into another one by itself. One that is saved as it turns has none: brought back like that it would turn
 * again at once, and be lost.
 */
final class ConversionTimes
{
    private static final String TADPOLE_AGE = "Age";
    private static final String ZOMBIFICATION = "TimeInOverworld";
    private static final String CURE = "ConversionTime";

    private ConversionTimes()
    {}

    /**
     * Puts the time back to what it was some ticks before.
     *
     * @param data what was saved of the entity
     */
    static void rewind(Entity entity, CompoundTag data, int ticks)
    {
        if (entity instanceof Tadpole)
        {
            data.putInt(TADPOLE_AGE, Math.max(0, Math.min(data.getIntOr(TADPOLE_AGE, 0), Tadpole.ticksToBeFrog) - ticks));
        }
        else if (entity instanceof AbstractPiglin || entity instanceof Hoglin)
        {
            data.putInt(ZOMBIFICATION, Math.max(0, data.getIntOr(ZOMBIFICATION, 0) - ticks));
        }
        else if (entity instanceof ZombieVillager villager && villager.isConverting())
        {
            data.putInt(CURE, Math.max(0, data.getIntOr(CURE, 0)) + ticks);
        }
    }
}
