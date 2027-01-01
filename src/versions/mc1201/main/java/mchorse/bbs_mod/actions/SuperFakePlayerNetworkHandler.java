package mchorse.bbs_mod.actions;

import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

import org.jetbrains.annotations.Nullable;

public class SuperFakePlayerNetworkHandler extends ServerGamePacketListenerImpl
{
    private static final Connection FAKE_CONNECTION = new Connection(PacketFlow.CLIENTBOUND);

    public SuperFakePlayerNetworkHandler(ServerPlayer player)
    {
        super(player.getServer(), FAKE_CONNECTION, player);
    }

    @Override
    public void send(Packet<?> packet, @Nullable PacketSendListener callbacks)
    {}
}
