package mchorse.bbs_mod.network;

import mchorse.bbs_mod.platform.ClientPackets;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

public class ClientPacketCrusher extends PacketCrusher
{
    @Override
    protected void sendBuffer(Player entity, Identifier identifier, FriendlyByteBuf buf)
    {
        if (!ClientNetwork.isIsBBSModOnServer())
        {
            return;
        }

        ClientPackets.send(identifier, buf);
    }
}
