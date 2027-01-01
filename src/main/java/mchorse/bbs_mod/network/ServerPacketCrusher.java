package mchorse.bbs_mod.network;

import mchorse.bbs_mod.platform.ServerPackets;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public class ServerPacketCrusher extends PacketCrusher
{
    @Override
    protected void sendBuffer(Player entity, Identifier identifier, FriendlyByteBuf buf)
    {
        ServerPackets.send((ServerPlayer) entity, identifier, buf);
    }
}
