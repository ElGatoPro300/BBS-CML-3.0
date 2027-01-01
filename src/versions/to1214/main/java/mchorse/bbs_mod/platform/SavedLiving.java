package mchorse.bbs_mod.platform;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/** A living entity that writes and reads what it adds to its saved data. */
public abstract class SavedLiving extends LivingEntity
{
    /** Sends compounds to the clients. */
    protected static final EntityDataSerializer<CompoundTag> COMPOUND = EntityDataSerializers.COMPOUND_TAG;

    protected SavedLiving(EntityType<? extends LivingEntity> type, Level world)
    {
        super(type, world);
    }

    protected abstract void writeData(CompoundTag data);

    protected abstract void readData(CompoundTag data);

    @Override
    public void addAdditionalSaveData(CompoundTag data)
    {
        super.addAdditionalSaveData(data);
        this.writeData(data);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag data)
    {
        super.readAdditionalSaveData(data);
        this.readData(data);
    }
}
