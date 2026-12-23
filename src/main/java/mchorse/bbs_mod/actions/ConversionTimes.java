package mchorse.bbs_mod.actions;

import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.AbstractPiglinEntity;
import net.minecraft.entity.mob.HoglinEntity;
import net.minecraft.entity.mob.ZombieVillagerEntity;
import net.minecraft.entity.passive.TadpoleEntity;
import net.minecraft.nbt.NbtCompound;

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
    static void rewind(Entity entity, NbtCompound data, int ticks)
    {
        if (entity instanceof TadpoleEntity)
        {
            data.putInt(TADPOLE_AGE, Math.max(0, Math.min(data.getInt(TADPOLE_AGE, 0), TadpoleEntity.MAX_TADPOLE_AGE) - ticks));
        }
        else if (entity instanceof AbstractPiglinEntity || entity instanceof HoglinEntity)
        {
            data.putInt(ZOMBIFICATION, Math.max(0, data.getInt(ZOMBIFICATION, 0) - ticks));
        }
        else if (entity instanceof ZombieVillagerEntity villager && villager.isConverting())
        {
            data.putInt(CURE, Math.max(0, data.getInt(CURE, 0)) + ticks);
        }
    }
}
