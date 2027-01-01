package mchorse.bbs_mod.platform;

import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import com.mojang.authlib.GameProfile;

/** A player that nobody is behind of. */
public abstract class PlatformFakePlayer extends ServerPlayer
{
    protected PlatformFakePlayer(ServerLevel world, GameProfile profile)
    {
        super(world.getServer(), world, profile, ClientInformation.createDefault());
    }

    @Override
    public void updateOptions(ClientInformation settings)
    {}
}
