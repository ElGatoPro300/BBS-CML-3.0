package mchorse.bbs_mod.platform;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/** A living entity that is told when it is hurt and drops what it has, and that can run commands. */
public abstract class CommandedLiving extends SavedLiving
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
    protected void actuallyHurt(ServerLevel world, DamageSource source, float amount)
    {
        this.onHurt(() -> super.actuallyHurt(world, source, amount));
    }

    @Override
    protected void dropEquipment(ServerLevel world)
    {
        super.dropEquipment(world);
        this.onDrop();
    }

    @Override
    public CommandSourceStack createCommandSourceStackForNameResolution(ServerLevel world)
    {
        return super.createCommandSourceStackForNameResolution(world).withPermission(LevelBasedPermissionSet.forLevel(PermissionLevel.byId(this.commandLevel())));
    }
}
