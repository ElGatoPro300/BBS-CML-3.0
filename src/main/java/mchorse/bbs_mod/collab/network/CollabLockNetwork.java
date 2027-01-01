package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.locks.AssetLock;
import mchorse.bbs_mod.collab.locks.AssetLockManager;
import mchorse.bbs_mod.collab.locks.AssetLockMode;
import mchorse.bbs_mod.collab.locks.AssetLockStore;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.network.ServerNetwork;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server-side channel registration and dispatch for per-asset lock synchronization.
 */
public final class CollabLockNetwork
{
    public static final ResourceLocation CLIENT_ASSET_LOCKS = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_asset_locks_sync");
    public static final ResourceLocation SERVER_ASSET_LOCK = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_asset_lock_set");

    public static void registerServer()
    {
        ServerNetwork.registerS2C(CLIENT_ASSET_LOCKS);
        ServerNetwork.registerC2S(SERVER_ASSET_LOCK);

        ServerPlayNetworking.registerGlobalReceiver(
            ServerNetwork.idFor(SERVER_ASSET_LOCK),
            (payload, context) -> handleSetAssetLock(context.server(), context.player(), payload.asPacketByteBuf())
        );
    }

    public static void sendAssetLocks(ServerPlayer player)
    {
        if (player == null)
        {
            return;
        }

        List<AssetLock> locks = AssetLockManager.snapshot();
        Map<UUID, String> knownPlayers = AssetLockManager.snapshotKnownPlayers();
        FriendlyByteBuf out = PacketByteBufs.create();

        out.writeInt(locks.size());

        for (AssetLock lock : locks)
        {
            out.writeUtf(lock.type.id);
            out.writeUtf(lock.assetId);
            out.writeUtf(lock.owner == null ? "" : lock.owner.toString());
            out.writeUtf(lock.ownerName == null ? "" : lock.ownerName);
            out.writeInt(lock.mode.ordinal());
            writeMembers(out, lock.whitelist);
            writeMembers(out, lock.blacklist);
        }

        writeMembers(out, knownPlayers);

        ServerPlayNetworking.send(player, ServerNetwork.BufPayload.from(out, ServerNetwork.idFor(CLIENT_ASSET_LOCKS)));
    }

    public static void broadcastAssetLocks(MinecraftServer server)
    {
        if (server == null)
        {
            return;
        }

        for (ServerPlayer player : server.getPlayerList().getPlayers())
        {
            sendAssetLocks(player);
        }
    }

    private static void writeMembers(FriendlyByteBuf out, Map<UUID, String> members)
    {
        out.writeInt(members.size());

        for (Map.Entry<UUID, String> entry : members.entrySet())
        {
            out.writeUUID(entry.getKey());
            out.writeUtf(entry.getValue() == null ? "" : entry.getValue());
        }
    }

    private static void handleSetAssetLock(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        String typeId = buf.readUtf(32);
        String assetId = buf.readUtf(512);
        int modeOrdinal = buf.readInt();
        int count = Math.max(0, Math.min(buf.readInt(), AssetLockStore.MAX_MEMBERS));
        Map<UUID, String> members = new LinkedHashMap<>();

        for (int i = 0; i < count; i++)
        {
            try
            {
                UUID id = buf.readUUID();
                String name = buf.readUtf(64);

                members.put(id, name);
            }
            catch (Exception e)
            {
                break;
            }
        }

        AssetLockType type = AssetLockType.byId(typeId);
        AssetLockMode mode = modeOrdinal < 0 ? null : AssetLockMode.byOrdinal(modeOrdinal);

        if (type == null || (modeOrdinal >= 0 && mode == null))
        {
            return;
        }

        server.execute(() -> AssetLockManager.set(player, type, assetId, mode, members));
    }

    private CollabLockNetwork()
    {}
}
