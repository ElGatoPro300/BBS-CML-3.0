package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.network.ServerNetwork;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.MinecraftClient;
import net.minecraft.network.PacketByteBuf;

import java.util.EnumSet;
import java.util.Set;

/**
 * Client receiver for {@link CollabPermissionNetwork#CLIENT_BBSOP_SYNC}.
 */
public final class CollabPermissionClientNetwork
{
    public static void registerClient()
    {
        ClientPlayNetworking.registerGlobalReceiver(
            ServerNetwork.idFor(CollabPermissionNetwork.CLIENT_BBSOP_SYNC),
            (payload, context) -> handleBbsOpSync(context.client(), payload.asPacketByteBuf())
        );
    }

    private static void handleBbsOpSync(MinecraftClient client, PacketByteBuf buf)
    {
        int level = buf.readInt();
        boolean whitelistMode = buf.readBoolean();
        Set<BbsOpDomain> domains = EnumSet.noneOf(BbsOpDomain.class);

        if (whitelistMode)
        {
            int count = Math.max(0, Math.min(64, buf.readInt()));

            for (int i = 0; i < count; i++)
            {
                BbsOpDomain domain = BbsOpDomain.byId(buf.readString());

                if (domain != null)
                {
                    domains.add(domain);
                }
            }
        }

        client.execute(() -> BbsOpClientState.applySync(level, whitelistMode, domains));
    }

    private CollabPermissionClientNetwork()
    {}
}
