package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.collab.locks.AssetLock;
import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.collab.locks.AssetLockMode;
import mchorse.bbs_mod.collab.locks.AssetLockStore;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.network.ServerNetwork;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

import net.minecraft.client.MinecraftClient;
import net.minecraft.network.PacketByteBuf;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Client-side networking for {@link CollabLockNetwork#CLIENT_ASSET_LOCKS} and
 * {@link CollabLockNetwork#SERVER_ASSET_LOCK}.
 */
public final class CollabLockClientNetwork
{
    public static void registerClient()
    {
        ClientPlayNetworking.registerGlobalReceiver(
            ServerNetwork.idFor(CollabLockNetwork.CLIENT_ASSET_LOCKS),
            (payload, context) -> handleAssetLocks(context.client(), payload.asPacketByteBuf())
        );
    }

    public static void sendAssetLock(AssetLockType type, String assetId, AssetLockMode mode, Map<UUID, String> members)
    {
        if (!BbsOpClientState.isConnected() || type == null || assetId == null || MinecraftClient.getInstance().player == null)
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeString(type.id);
        buf.writeString(assetId);
        buf.writeInt(mode == null ? -1 : mode.ordinal());

        if (mode == null || members == null)
        {
            buf.writeInt(0);
        }
        else
        {
            int count = Math.min(members.size(), AssetLockStore.MAX_MEMBERS);
            int written = 0;

            buf.writeInt(count);

            for (Map.Entry<UUID, String> entry : members.entrySet())
            {
                if (written++ >= count)
                {
                    break;
                }

                buf.writeUuid(entry.getKey());
                buf.writeString(entry.getValue() == null ? "" : entry.getValue());
            }
        }

        ClientPlayNetworking.send(ServerNetwork.BufPayload.from(buf, ServerNetwork.idFor(CollabLockNetwork.SERVER_ASSET_LOCK)));
    }

    private static void handleAssetLocks(MinecraftClient client, PacketByteBuf buf)
    {
        int count = Math.max(0, Math.min(buf.readInt(), AssetLockStore.MAX_LOCKS));
        List<AssetLock> locks = new ArrayList<>(count);

        for (int i = 0; i < count; i++)
        {
            try
            {
                AssetLockType type = AssetLockType.byId(buf.readString(32));
                String assetId = buf.readString(512);
                String owner = buf.readString(64);
                String ownerName = buf.readString(64);
                AssetLockMode mode = AssetLockMode.byOrdinal(buf.readInt());

                if (type == null || mode == null)
                {
                    return;
                }

                AssetLock lock = new AssetLock(type, assetId);

                if (!owner.isEmpty())
                {
                    try
                    {
                        lock.owner = UUID.fromString(owner);
                    }
                    catch (IllegalArgumentException ignored)
                    {}
                }

                lock.ownerName = ownerName;
                lock.mode = mode;

                readMembers(buf, lock.whitelist, AssetLockStore.MAX_MEMBERS);
                readMembers(buf, lock.blacklist, AssetLockStore.MAX_MEMBERS);
                locks.add(lock);
            }
            catch (Exception e)
            {
                break;
            }
        }

        Map<UUID, String> knownPlayers = new LinkedHashMap<>();

        if (buf.isReadable(Integer.BYTES))
        {
            readMembers(buf, knownPlayers, AssetLockStore.MAX_LOCKS);
        }

        client.execute(() -> AssetLockClient.sync(locks, knownPlayers));
    }

    private static void readMembers(PacketByteBuf buf, Map<UUID, String> target, int max)
    {
        int count = Math.max(0, Math.min(buf.readInt(), max));

        for (int i = 0; i < count; i++)
        {
            UUID id = buf.readUuid();
            String name = buf.readString(64);

            target.put(id, name);
        }
    }

    private CollabLockClientNetwork()
    {}
}
