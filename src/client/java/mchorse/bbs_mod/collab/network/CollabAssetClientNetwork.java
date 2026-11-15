package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.collab.sync.CollabAssetSyncClient;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.network.ServerNetwork;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

import net.minecraft.client.MinecraftClient;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * Client-side receivers and C2S requests for collab asset synchronization and model deletion.
 */
public final class CollabAssetClientNetwork
{
    private CollabAssetClientNetwork()
    {}

    public static void registerClient()
    {
        ClientPlayNetworking.registerGlobalReceiver(
            ServerNetwork.idFor(CollabAssetNetwork.CLIENT_SERVER_LIMITS),
            (payload, context) -> handleServerLimits(context.client(), payload.asPacketByteBuf())
        );
        ClientPlayNetworking.registerGlobalReceiver(
            ServerNetwork.idFor(CollabAssetNetwork.CLIENT_ASSET_MANIFEST),
            (payload, context) -> handleAssetManifest(context.client(), payload.asPacketByteBuf())
        );
        ClientPlayNetworking.registerGlobalReceiver(
            ServerNetwork.idFor(CollabAssetNetwork.CLIENT_ASSET_HINT),
            (payload, context) -> handleAssetHint(context.client(), payload.asPacketByteBuf())
        );
        ClientPlayNetworking.registerGlobalReceiver(
            ServerNetwork.idFor(CollabAssetNetwork.CLIENT_ASSET_FILE),
            (payload, context) -> handleAssetFile(context.client(), payload.asPacketByteBuf())
        );
        ClientPlayNetworking.registerGlobalReceiver(
            ServerNetwork.idFor(CollabAssetNetwork.CLIENT_ASSETS_CHANGED),
            (payload, context) -> CollabAssetSyncClient.handleAssetsChanged(context.client())
        );
        ClientPlayNetworking.registerGlobalReceiver(
            ServerNetwork.idFor(CollabAssetNetwork.CLIENT_MODEL_DELETED),
            (payload, context) ->
            {
                String modelId = payload.asPacketByteBuf().readString();

                CollabAssetSyncClient.handleModelDeleted(context.client(), modelId);
            }
        );
    }

    public static void sendManifestVersionQuery(long version)
    {
        if (!canSend(CollabAssetNetwork.SERVER_ASSET_RESYNC))
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeLong(version);
        ClientPlayNetworking.send(ServerNetwork.BufPayload.from(buf, ServerNetwork.idFor(CollabAssetNetwork.SERVER_ASSET_RESYNC)));
    }

    public static void sendSyncPref(boolean receive)
    {
        if (!canSend(CollabAssetNetwork.SERVER_SYNC_PREF))
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeBoolean(receive);
        ClientPlayNetworking.send(ServerNetwork.BufPayload.from(buf, ServerNetwork.idFor(CollabAssetNetwork.SERVER_SYNC_PREF)));
    }

    public static void sendAssetRequest(List<String> paths)
    {
        if (paths == null || paths.isEmpty() || !canSend(CollabAssetNetwork.SERVER_ASSET_REQUEST))
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeInt(paths.size());

        for (String path : paths)
        {
            buf.writeString(path);
        }

        ClientPlayNetworking.send(ServerNetwork.BufPayload.from(buf, ServerNetwork.idFor(CollabAssetNetwork.SERVER_ASSET_REQUEST)));
    }

    public static void sendAssetUploadSlice(String relPath, int seq, int totalSlices, long totalSize, String sha1, long mtime, long baseMtime, byte[] slice)
    {
        if (slice == null || !canSend(CollabAssetNetwork.SERVER_ASSET_UPLOAD))
        {
            return;
        }

        ClientNetwork.sendCrushed(CollabAssetNetwork.SERVER_ASSET_UPLOAD, slice, (out) ->
        {
            out.writeString(relPath);
            out.writeInt(seq);
            out.writeInt(totalSlices);
            out.writeLong(totalSize);
            out.writeString(sha1);
            out.writeLong(mtime);
            out.writeLong(baseMtime);
        });
    }

    public static void sendAssetReport(MapType report, boolean delta)
    {
        Identifier channel = delta ? CollabAssetNetwork.SERVER_ASSET_REPORT_DELTA : CollabAssetNetwork.SERVER_ASSET_REPORT;

        if (report == null || !canSend(channel))
        {
            return;
        }

        ClientNetwork.sendCrushed(channel, report, null);
    }

    public static void sendModelDeleteRequest(String modelId)
    {
        if (!canSend(CollabAssetNetwork.SERVER_MODEL_DELETE_REQUEST))
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeString(modelId == null ? "" : modelId);
        ClientPlayNetworking.send(ServerNetwork.BufPayload.from(buf, ServerNetwork.idFor(CollabAssetNetwork.SERVER_MODEL_DELETE_REQUEST)));
    }

    public static void sendModelDeleteDecision(long entryId, boolean approve)
    {
        if (!canSend(CollabAssetNetwork.SERVER_MODEL_DELETE_DECISION))
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeLong(entryId);
        buf.writeBoolean(approve);
        ClientPlayNetworking.send(ServerNetwork.BufPayload.from(buf, ServerNetwork.idFor(CollabAssetNetwork.SERVER_MODEL_DELETE_DECISION)));
    }

    private static boolean canSend(Identifier channel)
    {
        return CollabAssetSyncClient.isConnected()
            && MinecraftClient.getInstance().player != null
            && ClientPlayNetworking.canSend(ServerNetwork.idFor(channel));
    }

    private static void handleServerLimits(MinecraftClient client, PacketByteBuf buf)
    {
        int maxMb = buf.isReadable(4) ? buf.readInt() : 256;

        CollabAssetSyncClient.handleServerLimits(client, maxMb);
    }

    private static void handleAssetManifest(MinecraftClient client, PacketByteBuf buf)
    {
        ClientNetwork.receiveCrushed(buf, (bytes, header) ->
        {
            boolean unchanged = header != null && header.isReadable(1) && header.readBoolean();
            long version = header != null && header.isReadable(8) ? header.readLong() : -1L;

            try
            {
                BaseType data = bytes == null ? new MapType() : DataStorageUtils.readFromBytes(bytes);
                MapType manifest = data != null && data.isMap() ? data.asMap() : new MapType();

                CollabAssetSyncClient.handleManifest(client, manifest, unchanged, version);
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        });
    }

    private static void handleAssetHint(MinecraftClient client, PacketByteBuf buf)
    {
        ClientNetwork.receiveCrushed(buf, (bytes, header) ->
        {
            try
            {
                BaseType data = bytes == null ? null : DataStorageUtils.readFromBytes(bytes);

                if (data != null && data.isMap())
                {
                    CollabAssetSyncClient.handleAssetHint(client, data.asMap());
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        });
    }

    private static void handleAssetFile(MinecraftClient client, PacketByteBuf buf)
    {
        ClientNetwork.receiveCrushed(buf, (bytes, header) ->
        {
            if (bytes != null && header != null && header.isReadable())
            {
                String relPath = header.readString();
                boolean isPush = header.readBoolean();
                int seq = header.readInt();
                int totalSlices = header.readInt();
                long totalSize = header.readLong();
                String expectedSha1 = header.readString();
                long serverMtime = header.isReadable(8) ? header.readLong() : 0L;

                CollabAssetSyncClient.handleAssetFileSlice(client, relPath, isPush, seq, totalSlices, totalSize, expectedSha1, serverMtime, bytes);
            }
        });
    }
}
