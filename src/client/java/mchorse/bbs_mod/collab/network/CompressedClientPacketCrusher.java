package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.network.ClientPacketCrusher;
import mchorse.bbs_mod.network.IBufferReceiver;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.Collection;
import java.util.function.Consumer;

/**
 * Client-side {@link ClientPacketCrusher} that applies {@link PacketCompression} for large payloads.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public class CompressedClientPacketCrusher extends ClientPacketCrusher
{
    @Override
    public void send(Collection<Player> entities, ResourceLocation identifier, byte[] bytes, Consumer<FriendlyByteBuf> consumer)
    {
        super.send(entities, identifier, PacketCompression.encode(bytes), consumer);
    }

    @Override
    public void receive(FriendlyByteBuf buf, IBufferReceiver receiver)
    {
        super.receive(buf, (bytes, packetByteBuf) -> receiver.receiveBuffer(PacketCompression.decode(bytes), packetByteBuf));
    }
}
