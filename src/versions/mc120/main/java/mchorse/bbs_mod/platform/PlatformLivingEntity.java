package mchorse.bbs_mod.platform;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/** A living entity that says its tracked data in {@link #defineData}. */
public abstract class PlatformLivingEntity extends CommandedLiving
{
    protected PlatformLivingEntity(EntityType<? extends LivingEntity> type, Level world)
    {
        super(type, world);
    }

    /** Called from the constructor of the game: the fields of the entity have no value yet. */
    protected abstract void defineData();

    protected final <T> void define(EntityDataAccessor<T> key, T value)
    {
        this.entityData.define(key, value);
    }

    @Override
    protected void defineSynchedData()
    {
        super.defineSynchedData();
        this.defineData();
    }
}
