package mchorse.bbs_mod.platform;

import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** The packets of the mod on the side of the server: an identifier and its bytes. */
public final class ServerPackets
{
    private ServerPackets()
    {}

    /** Says that the packet goes from the client to the server, which only the versions since 1.20.5 have to know. */
    public static void registerC2S(Identifier id)
    {}

    /** Says that the packet goes from the server to the client, which only the versions since 1.20.5 have to know. */
    public static void registerS2C(Identifier id)
    {}

    public static void receive(Identifier id, Receiver receiver)
    {
        ServerPlayNetworking.registerGlobalReceiver(id, (server, player, handler, buf, responder) -> receiver.receive(server, player, buf));
    }

    public static void send(ServerPlayer player, Identifier id, FriendlyByteBuf buf)
    {
        ServerPlayNetworking.send(player, id, buf);
    }

    /** To the player that is joining. */
    public static void send(PacketSender sender, Identifier id, FriendlyByteBuf buf)
    {
        sender.sendPacket(id, buf);
    }

    public interface Receiver
    {
        void receive(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf);
    }
}
