package mchorse.bbs_mod.platform;

import net.minecraft.server.level.ServerLevel;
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
    protected int getPermissionLevel()
    {
        return 2;
    }

    @Override
    public boolean shouldInformAdmins()
    {
        return false;
    }

    @Override
    public boolean acceptsSuccess()
    {
        return false;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource damageSource)
    {
        return true;
    }

    /** What it does when something makes it ride. */
    protected abstract boolean ride(Entity vehicle, boolean force);

    @Override
    public boolean startRiding(Entity vehicle, boolean force)
    {
        return this.ride(vehicle, force);
    }
}
