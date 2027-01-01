package mchorse.bbs_mod.platform;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/** A living entity that says its tracked data in {@link #defineData}. */
public abstract class PlatformLivingEntity extends CommandedLiving
{
    /* Only there while the game asks for the data, from the constructor of the entity: it cannot have a value of its own here */
    private SynchedEntityData.Builder builder;

    protected PlatformLivingEntity(EntityType<? extends LivingEntity> type, Level world)
    {
        super(type, world);
    }

    /** Called from the constructor of the game: the fields of the entity have no value yet. */
    protected abstract void defineData();

    protected final <T> void define(EntityDataAccessor<T> key, T value)
    {
        this.builder.define(key, value);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder)
    {
        super.defineSynchedData(builder);
        this.builder = builder;
        this.defineData();
        this.builder = null;
    }
}
