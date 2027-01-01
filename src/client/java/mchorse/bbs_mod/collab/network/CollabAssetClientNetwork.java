package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.collab.sync.CollabAssetSyncClient;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.platform.ClientPackets;

import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;

import io.netty.buffer.Unpooled;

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
        ClientPackets.receive(
            CollabAssetNetwork.CLIENT_SERVER_LIMITS,
            (client, buf) -> handleServerLimits(client, buf)
        );
        ClientPackets.receive(
            CollabAssetNetwork.CLIENT_ASSET_MANIFEST,
            (client, buf) -> handleAssetManifest(client, buf)
        );
        ClientPackets.receive(
            CollabAssetNetwork.CLIENT_ASSET_HINT,
            (client, buf) -> handleAssetHint(client, buf)
        );
        ClientPackets.receive(
            CollabAssetNetwork.CLIENT_ASSET_FILE,
            (client, buf) -> handleAssetFile(client, buf)
        );
        ClientPackets.receive(
            CollabAssetNetwork.CLIENT_ASSETS_CHANGED,
            (client, buf) -> CollabAssetSyncClient.handleAssetsChanged(client)
        );
        ClientPackets.receive(
            CollabAssetNetwork.CLIENT_MODEL_DELETED,
            (client, buf) ->
            {
                String modelId = buf.readUtf();

                CollabAssetSyncClient.handleModelDeleted(client, modelId);
            }
        );
    }

    public static void sendManifestVersionQuery(long version)
    {
        if (!canSend(CollabAssetNetwork.SERVER_ASSET_RESYNC))
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeLong(version);
        ClientPackets.send(CollabAssetNetwork.SERVER_ASSET_RESYNC, buf);
    }

    public static void sendSyncPref(boolean receive)
    {
        if (!canSend(CollabAssetNetwork.SERVER_SYNC_PREF))
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeBoolean(receive);
        ClientPackets.send(CollabAssetNetwork.SERVER_SYNC_PREF, buf);
    }

    public static void sendAssetRequest(List<String> paths)
    {
        if (paths == null || paths.isEmpty() || !canSend(CollabAssetNetwork.SERVER_ASSET_REQUEST))
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeInt(paths.size());

        for (String path : paths)
        {
            buf.writeUtf(path);
        }

        ClientPackets.send(CollabAssetNetwork.SERVER_ASSET_REQUEST, buf);
    }

    public static void sendAssetUploadSlice(String relPath, int seq, int totalSlices, long totalSize, String sha1, long mtime, long baseMtime, byte[] slice)
    {
        if (slice == null || !canSend(CollabAssetNetwork.SERVER_ASSET_UPLOAD))
        {
            return;
        }

        ClientNetwork.sendCrushed(CollabAssetNetwork.SERVER_ASSET_UPLOAD, slice, (out) ->
        {
            out.writeUtf(relPath);
            out.writeInt(seq);
            out.writeInt(totalSlices);
            out.writeLong(totalSize);
            out.writeUtf(sha1);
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

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(modelId == null ? "" : modelId);
        ClientPackets.send(CollabAssetNetwork.SERVER_MODEL_DELETE_REQUEST, buf);
    }

    public static void sendModelDeleteDecision(long entryId, boolean approve)
    {
        if (!canSend(CollabAssetNetwork.SERVER_MODEL_DELETE_DECISION))
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeLong(entryId);
        buf.writeBoolean(approve);
        ClientPackets.send(CollabAssetNetwork.SERVER_MODEL_DELETE_DECISION, buf);
    }

    private static boolean canSend(Identifier channel)
    {
        return CollabAssetSyncClient.isConnected()
            && Minecraft.getInstance().player != null
            && ClientPackets.canSend(channel);
    }

    private static void handleServerLimits(Minecraft client, FriendlyByteBuf buf)
    {
        int maxMb = buf.isReadable(4) ? buf.readInt() : 256;

        CollabAssetSyncClient.handleServerLimits(client, maxMb);
    }

    private static void handleAssetManifest(Minecraft client, FriendlyByteBuf buf)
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

    private static void handleAssetHint(Minecraft client, FriendlyByteBuf buf)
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

    private static void handleAssetFile(Minecraft client, FriendlyByteBuf buf)
    {
        ClientNetwork.receiveCrushed(buf, (bytes, header) ->
        {
            if (bytes != null && header != null && header.isReadable())
            {
                String relPath = header.readUtf();
                boolean isPush = header.readBoolean();
                int seq = header.readInt();
                int totalSlices = header.readInt();
                long totalSize = header.readLong();
                String expectedSha1 = header.readUtf();
                long serverMtime = header.isReadable(8) ? header.readLong() : 0L;

                CollabAssetSyncClient.handleAssetFileSlice(client, relPath, isPush, seq, totalSlices, totalSize, expectedSha1, serverMtime, bytes);
            }
        });
    }
}
