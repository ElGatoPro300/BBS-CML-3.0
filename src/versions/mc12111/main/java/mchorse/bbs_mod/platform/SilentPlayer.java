package mchorse.bbs_mod.platform;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;

import com.mojang.authlib.GameProfile;

/** A player whose commands do not tell the operators what they did, and that nothing hurts. */
public abstract class SilentPlayer extends PlatformFakePlayer
{
    protected SilentPlayer(ServerLevel world, GameProfile profile)
    {
        super(world, profile);
    }

    @Override
    public PermissionSet permissions()
    {
        return LevelBasedPermissionSet.forLevel(PermissionLevel.byId(2));
    }

    @Override
    public CommandSourceStack createCommandSourceStack()
    {
        return super.createCommandSourceStack().withSuppressedOutput();
    }

    @Override
    public boolean isInvulnerableTo(ServerLevel world, DamageSource damageSource)
    {
        return true;
    }

    /** What it does when something makes it ride. */
    protected abstract boolean ride(Entity vehicle, boolean force);

    @Override
    public boolean startRiding(Entity vehicle, boolean force, boolean emitEvent)
    {
        return this.ride(vehicle, force);
    }
}
