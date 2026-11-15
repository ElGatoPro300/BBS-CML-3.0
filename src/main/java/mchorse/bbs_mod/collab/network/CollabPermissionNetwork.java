package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.network.ServerNetwork;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.Set;

/**
 * Server-side S2C channel registration and dispatch for {@code /bbsop} permissions.
 */
public final class CollabPermissionNetwork
{
    public static final Identifier CLIENT_BBSOP_SYNC = Identifier.of(BBSMod.MOD_ID, "collab_bbsop_sync");

    public static void registerServer()
    {
        ServerNetwork.registerS2C(CLIENT_BBSOP_SYNC);
    }

    public static void sendBbsOpSync(ServerPlayerEntity player, int level, Set<BbsOpDomain> whitelist)
    {
        if (player == null)
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeInt(level);
        buf.writeBoolean(whitelist != null);

        if (whitelist != null)
        {
            buf.writeInt(whitelist.size());

            for (BbsOpDomain domain : whitelist)
            {
                buf.writeString(domain.id);
            }
        }

        ServerPlayNetworking.send(player, ServerNetwork.BufPayload.from(buf, ServerNetwork.idFor(CLIENT_BBSOP_SYNC)));
    }

    private CollabPermissionNetwork()
    {}
}
