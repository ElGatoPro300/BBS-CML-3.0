package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.network.IBufferReceiver;
import mchorse.bbs_mod.network.ServerPacketCrusher;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.Collection;
import java.util.function.Consumer;

/**
 * Server-side {@link ServerPacketCrusher} that applies {@link PacketCompression} for large payloads.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public class CompressedServerPacketCrusher extends ServerPacketCrusher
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
