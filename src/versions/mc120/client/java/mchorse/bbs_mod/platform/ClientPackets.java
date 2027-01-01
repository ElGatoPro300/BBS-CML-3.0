package mchorse.bbs_mod.platform;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/** The packets of the mod on the side of the client: an identifier and its bytes. */
public final class ClientPackets
{
    private ClientPackets()
    {}

    public static void receive(ResourceLocation id, Receiver receiver)
    {
        ClientPlayNetworking.registerGlobalReceiver(id, (client, handler, buf, responder) -> receiver.receive(client, buf));
    }

    public static void send(ResourceLocation id, FriendlyByteBuf buf)
    {
        ClientPlayNetworking.send(id, buf);
    }

    /** @return whether the server knows the packet */
    public static boolean canSend(ResourceLocation id)
    {
        return ClientPlayNetworking.canSend(id);
    }

    public interface Receiver
    {
        void receive(Minecraft client, FriendlyByteBuf buf);
    }
}
