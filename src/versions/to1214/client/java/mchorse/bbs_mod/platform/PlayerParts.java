package mchorse.bbs_mod.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import com.mojang.authlib.GameProfile;

/** Reaches what the game keeps for the players: which parts of their skin are shown. */
public abstract class PlayerParts extends Player
{
    public static EntityDataAccessor<Byte> getModelParts()
    {
        return DATA_PLAYER_MODE_CUSTOMISATION;
    }

    private PlayerParts(Level world, BlockPos pos, float yaw, GameProfile gameProfile)
    {
        super(world, pos, yaw, gameProfile);
    }

    @Override
    public boolean isSpectator()
    {
        return false;
    }

    @Override
    public boolean isCreative()
    {
        return false;
    }
}
