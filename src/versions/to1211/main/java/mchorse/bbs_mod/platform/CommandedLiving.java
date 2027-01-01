package mchorse.bbs_mod.platform;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/** A living entity that is told when it is hurt and drops what it has, and that can run commands. */
public abstract class CommandedLiving extends LivingEntity
{
    protected CommandedLiving(EntityType<? extends LivingEntity> type, Level world)
    {
        super(type, world);
    }

    /** The damage is taken inside of {@code damage}, which has to be called. */
    protected abstract void onHurt(Runnable damage);

    /** After it dropped what it wears. */
    protected abstract void onDrop();

    /** The permission level of its commands. */
    protected abstract int commandLevel();

    @Override
    protected void actuallyHurt(DamageSource source, float amount)
    {
        this.onHurt(() -> super.actuallyHurt(source, amount));
    }

    @Override
    protected void dropEquipment()
    {
        super.dropEquipment();
        this.onDrop();
    }

    @Override
    protected int getPermissionLevel()
    {
        return this.commandLevel();
    }
}
