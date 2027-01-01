package mchorse.bbs_mod.platform;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;

import com.mojang.authlib.GameProfile;

/** A player whose commands do not tell the operators what they did, and that nothing hurts. */
public abstract class SilentPlayer extends PlatformFakePlayer
{
    protected SilentPlayer(ServerLevel world, GameProfile profile)
    {
        super(world, profile);
    }

    @Override
    public int getPermissionLevel()
    {
        return 2;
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
}
