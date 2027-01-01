package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.behaviors.BehaviorLogManager;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;
import mchorse.bbs_mod.collab.permissions.BbsOpStore;
import mchorse.bbs_mod.network.ServerNetwork;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Set;
import java.util.UUID;

/**
 * Server-side channel registration and dispatch for {@code /bbsop} permissions
 * and UI-driven manager edits.
 */
public final class CollabPermissionNetwork
{
    public static final ResourceLocation CLIENT_BBSOP_SYNC = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_bbsop_sync");
    public static final ResourceLocation SERVER_SET_BBSOP = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_bbsop_set");
    public static final ResourceLocation SERVER_SET_BBSOP_GRANT = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_bbsop_grant");

    public static void registerServer()
    {
        ServerNetwork.registerS2C(CLIENT_BBSOP_SYNC);
        ServerNetwork.registerC2S(SERVER_SET_BBSOP);
        ServerNetwork.registerC2S(SERVER_SET_BBSOP_GRANT);

        ServerPlayNetworking.registerGlobalReceiver(
            ServerNetwork.idFor(SERVER_SET_BBSOP),
            (payload, context) -> handleSetBbsOp(context.server(), context.player(), payload.asPacketByteBuf())
        );
        ServerPlayNetworking.registerGlobalReceiver(
            ServerNetwork.idFor(SERVER_SET_BBSOP_GRANT),
            (payload, context) -> handleSetBbsOpGrant(context.server(), context.player(), payload.asPacketByteBuf())
        );
    }

    public static void sendBbsOpSync(ServerPlayer player, int level, Set<BbsOpDomain> whitelist)
    {
        if (player == null)
        {
            return;
        }

        FriendlyByteBuf buf = PacketByteBufs.create();

        buf.writeInt(level);
        buf.writeBoolean(whitelist != null);

        if (whitelist != null)
        {
            buf.writeInt(whitelist.size());

            for (BbsOpDomain domain : whitelist)
            {
                buf.writeUtf(domain.id);
            }
        }

        ServerPlayNetworking.send(player, ServerNetwork.BufPayload.from(buf, ServerNetwork.idFor(CLIENT_BBSOP_SYNC)));
    }

    private static void handleSetBbsOp(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (buf.readableBytes() < 20)
        {
            return;
        }

        UUID targetId = buf.readUUID();
        int level = Math.max(BbsOpStore.LEVEL_VIEW_ONLY, Math.min(BbsOpStore.LEVEL_ADMIN, buf.readInt()));

        server.execute(() ->
        {
            if (!BehaviorLogManager.isManager(server, player))
            {
                return;
            }

            BbsOpManager.setLevel(server, targetId, level);
        });
    }

    private static void handleSetBbsOpGrant(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        UUID targetId = buf.readUUID();
        String domainId = buf.readUtf(64);
        boolean allowed = buf.readBoolean();

        server.execute(() ->
        {
            if (!BehaviorLogManager.isManager(server, player))
            {
                return;
            }

            BbsOpDomain domain = BbsOpDomain.byId(domainId);

            if (domain != null)
            {
                BbsOpManager.setGrant(server, targetId, domain, allowed);
            }
        });
    }

    private CollabPermissionNetwork()
    {}
}
