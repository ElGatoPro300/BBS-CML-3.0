package mchorse.bbs_mod.platform;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** A projectile that writes and reads what it adds to its saved data. */
public abstract class SavedProjectile extends Projectile
{
    public SavedProjectile(EntityType<? extends Projectile> type, Level world)
    {
        super(type, world);
    }

    protected abstract void writeData(CompoundTag data);

    protected abstract void readData(CompoundTag data);

    @Override
    public void addAdditionalSaveData(ValueOutput output)
    {
        super.addAdditionalSaveData(output);

        CompoundTag data = new CompoundTag();

        this.writeData(data);
        SavedViews.write(output, data);
    }

    @Override
    public void readAdditionalSaveData(ValueInput input)
    {
        super.readAdditionalSaveData(input);
        this.readData(SavedViews.read(input));
    }
}
