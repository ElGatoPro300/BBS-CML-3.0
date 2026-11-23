package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.network.ClientPacketCrusher;
import mchorse.bbs_mod.network.IBufferReceiver;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;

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
    public void send(Collection<PlayerEntity> entities, Identifier identifier, byte[] bytes, Consumer<PacketByteBuf> consumer)
    {
        super.send(entities, identifier, PacketCompression.encode(bytes), consumer);
    }

    @Override
    public void receive(PacketByteBuf buf, IBufferReceiver receiver)
    {
        super.receive(buf, (bytes, packetByteBuf) -> receiver.receiveBuffer(PacketCompression.decode(bytes), packetByteBuf));
    }
}
