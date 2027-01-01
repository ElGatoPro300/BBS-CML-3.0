package mchorse.bbs_mod.platform;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;

/** A projectile that runs commands, without telling anybody what they did. */
public abstract class CommandedProjectile extends SavedProjectile
{
    public CommandedProjectile(EntityType<? extends Projectile> type, Level world)
    {
        super(type, world);
    }

    /** The permission level of its commands. */
    protected abstract int commandLevel();

    /** What the blocks it is in do to it. */
    protected final void touchBlocks()
    {
        this.applyEffectsFromBlocks();
    }

    @Override
    public CommandSourceStack createCommandSourceStackForNameResolution(ServerLevel world)
    {
        return super.createCommandSourceStackForNameResolution(world).withPermission(LevelBasedPermissionSet.forLevel(PermissionLevel.byId(this.commandLevel()))).withSuppressedOutput();
    }
}
