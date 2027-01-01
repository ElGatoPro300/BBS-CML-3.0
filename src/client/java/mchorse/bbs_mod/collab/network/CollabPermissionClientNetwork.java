package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.platform.ClientPackets;

import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;

import io.netty.buffer.Unpooled;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Client-side receivers and S2C/C2S dispatch for {@code /bbsop} permissions.
 */
public final class CollabPermissionClientNetwork
{
    public static void registerClient()
    {
        ClientPackets.receive(
            CollabPermissionNetwork.CLIENT_BBSOP_SYNC,
            (client, buf) -> handleBbsOpSync(client, buf)
        );
    }

    public static void sendSetBbsOp(UUID targetId, int level)
    {
        if (targetId == null || !ClientPackets.canSend(CollabPermissionNetwork.SERVER_SET_BBSOP))
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUUID(targetId);
        buf.writeInt(level);

        ClientPackets.send(CollabPermissionNetwork.SERVER_SET_BBSOP, buf);
    }

    public static void sendSetBbsOpGrant(UUID targetId, String domainId, boolean allow)
    {
        if (targetId == null || domainId == null
            || !ClientPackets.canSend(CollabPermissionNetwork.SERVER_SET_BBSOP_GRANT))
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUUID(targetId);
        buf.writeUtf(domainId);
        buf.writeBoolean(allow);

        ClientPackets.send(CollabPermissionNetwork.SERVER_SET_BBSOP_GRANT, buf);
    }

    private static void handleBbsOpSync(Minecraft client, FriendlyByteBuf buf)
    {
        int level = buf.readInt();
        boolean whitelistMode = buf.readBoolean();
        Set<BbsOpDomain> domains = EnumSet.noneOf(BbsOpDomain.class);

        if (whitelistMode)
        {
            int count = Math.max(0, Math.min(64, buf.readInt()));

            for (int i = 0; i < count; i++)
            {
                BbsOpDomain domain = BbsOpDomain.byId(buf.readUtf());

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
