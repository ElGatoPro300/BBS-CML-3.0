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

import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server-side channel registration and dispatch for per-asset lock synchronization.
 */
public final class CollabLockNetwork
{
    public static final Identifier CLIENT_ASSET_LOCKS = Identifier.of(BBSMod.MOD_ID, "collab_asset_locks_sync");
    public static final Identifier SERVER_ASSET_LOCK = Identifier.of(BBSMod.MOD_ID, "collab_asset_lock_set");

    public static void registerServer()
    {
        ServerNetwork.registerS2C(CLIENT_ASSET_LOCKS);
        ServerNetwork.registerC2S(SERVER_ASSET_LOCK);

        ServerPlayNetworking.registerGlobalReceiver(
            ServerNetwork.idFor(SERVER_ASSET_LOCK),
            (payload, context) -> handleSetAssetLock(context.server(), context.player(), payload.asPacketByteBuf())
        );
    }

    public static void sendAssetLocks(ServerPlayerEntity player)
    {
        if (player == null)
        {
            return;
        }

        List<AssetLock> locks = AssetLockManager.snapshot();
        Map<UUID, String> knownPlayers = AssetLockManager.snapshotKnownPlayers();
        PacketByteBuf out = PacketByteBufs.create();

        out.writeInt(locks.size());

        for (AssetLock lock : locks)
        {
            out.writeString(lock.type.id);
            out.writeString(lock.assetId);
            out.writeString(lock.owner == null ? "" : lock.owner.toString());
            out.writeString(lock.ownerName == null ? "" : lock.ownerName);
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

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList())
        {
            sendAssetLocks(player);
        }
    }

    private static void writeMembers(PacketByteBuf out, Map<UUID, String> members)
    {
        out.writeInt(members.size());

        for (Map.Entry<UUID, String> entry : members.entrySet())
        {
            out.writeUuid(entry.getKey());
            out.writeString(entry.getValue() == null ? "" : entry.getValue());
        }
    }

    private static void handleSetAssetLock(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        String typeId = buf.readString(32);
        String assetId = buf.readString(512);
        int modeOrdinal = buf.readInt();
        int count = Math.max(0, Math.min(buf.readInt(), AssetLockStore.MAX_MEMBERS));
        Map<UUID, String> members = new LinkedHashMap<>();

        for (int i = 0; i < count; i++)
        {
            try
            {
                UUID id = buf.readUuid();
                String name = buf.readString(64);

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
