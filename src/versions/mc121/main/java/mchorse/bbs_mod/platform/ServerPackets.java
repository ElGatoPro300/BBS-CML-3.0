package mchorse.bbs_mod.platform;

import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** The packets of the mod on the side of the server: an identifier and its bytes. */
public final class ServerPackets
{
    private ServerPackets()
    {}

    /** Says that the packet goes from the client to the server. */
    public static void registerC2S(ResourceLocation id)
    {
        PayloadTypeRegistry.playC2S().register(BufPayload.idOf(id), BufPayload.codecOf(BufPayload.idOf(id)));
    }

    /** Says that the packet goes from the server to the client. */
    public static void registerS2C(ResourceLocation id)
    {
        PayloadTypeRegistry.playS2C().register(BufPayload.idOf(id), BufPayload.codecOf(BufPayload.idOf(id)));
    }

    public static void receive(ResourceLocation id, Receiver receiver)
    {
        ServerPlayNetworking.registerGlobalReceiver(BufPayload.idOf(id), (payload, context) -> receiver.receive(context.server(), context.player(), payload.asPacketByteBuf()));
    }

    /** The buffer is not consumed, as the same one can be sent to several players. */
    public static void send(ServerPlayer player, ResourceLocation id, FriendlyByteBuf buf)
    {
        ServerPlayNetworking.send(player, BufPayload.from(buf, BufPayload.idOf(id)));
    }

    /** To the player that is joining. */
    public static void send(PacketSender sender, ResourceLocation id, FriendlyByteBuf buf)
    {
        sender.sendPacket(BufPayload.from(buf, BufPayload.idOf(id)));
    }

    public interface Receiver
    {
        void receive(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf);
    }
}
