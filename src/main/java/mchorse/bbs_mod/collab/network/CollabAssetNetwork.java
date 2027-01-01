package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.sync.CollabAssetSyncServer;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.network.ServerNetwork;
import mchorse.bbs_mod.platform.Ids;
import mchorse.bbs_mod.platform.ServerPackets;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Server-side network channels and handlers for collab asset sync, streaming sliced
 * asset transfers, peer inventory reporting, and server model deletion workflow.
 */
public final class CollabAssetNetwork
{
    public static final ResourceLocation CLIENT_SERVER_LIMITS = Ids.of(BBSMod.MOD_ID, "collab_server_limits");
    public static final ResourceLocation CLIENT_ASSET_MANIFEST = Ids.of(BBSMod.MOD_ID, "collab_asset_manifest");
    public static final ResourceLocation CLIENT_ASSET_HINT = Ids.of(BBSMod.MOD_ID, "collab_asset_hint");
    public static final ResourceLocation CLIENT_ASSET_FILE = Ids.of(BBSMod.MOD_ID, "collab_asset_file");
    public static final ResourceLocation CLIENT_ASSETS_CHANGED = Ids.of(BBSMod.MOD_ID, "collab_assets_changed");
    public static final ResourceLocation CLIENT_MODEL_DELETED = Ids.of(BBSMod.MOD_ID, "collab_model_deleted");

    public static final ResourceLocation SERVER_ASSET_RESYNC = Ids.of(BBSMod.MOD_ID, "collab_asset_resync");
    public static final ResourceLocation SERVER_ASSET_REQUEST = Ids.of(BBSMod.MOD_ID, "collab_asset_request");
    public static final ResourceLocation SERVER_ASSET_UPLOAD = Ids.of(BBSMod.MOD_ID, "collab_asset_upload");
    public static final ResourceLocation SERVER_SYNC_PREF = Ids.of(BBSMod.MOD_ID, "collab_sync_pref");
    public static final ResourceLocation SERVER_ASSET_REPORT = Ids.of(BBSMod.MOD_ID, "collab_asset_report");
    public static final ResourceLocation SERVER_ASSET_REPORT_DELTA = Ids.of(BBSMod.MOD_ID, "collab_asset_report_delta");
    public static final ResourceLocation SERVER_MODEL_DELETE_REQUEST = Ids.of(BBSMod.MOD_ID, "collab_model_delete_request");
    public static final ResourceLocation SERVER_MODEL_DELETE_DECISION = Ids.of(BBSMod.MOD_ID, "collab_model_delete_decision");

    private CollabAssetNetwork()
    {}

    public static void registerServer()
    {
        ServerPackets.registerS2C(CLIENT_SERVER_LIMITS);
        ServerPackets.registerS2C(CLIENT_ASSET_MANIFEST);
        ServerPackets.registerS2C(CLIENT_ASSET_HINT);
        ServerPackets.registerS2C(CLIENT_ASSET_FILE);
        ServerPackets.registerS2C(CLIENT_ASSETS_CHANGED);
        ServerPackets.registerS2C(CLIENT_MODEL_DELETED);

        ServerPackets.registerC2S(SERVER_ASSET_RESYNC);
        ServerPackets.registerC2S(SERVER_ASSET_REQUEST);
        ServerPackets.registerC2S(SERVER_ASSET_UPLOAD);
        ServerPackets.registerC2S(SERVER_SYNC_PREF);
        ServerPackets.registerC2S(SERVER_ASSET_REPORT);
        ServerPackets.registerC2S(SERVER_ASSET_REPORT_DELTA);
        ServerPackets.registerC2S(SERVER_MODEL_DELETE_REQUEST);
        ServerPackets.registerC2S(SERVER_MODEL_DELETE_DECISION);

        ServerPackets.receive(
            SERVER_ASSET_RESYNC,
            (server, player, buf) -> handleAssetResync(server, player, buf)
        );
        ServerPackets.receive(
            SERVER_ASSET_REQUEST,
            (server, player, buf) -> handleAssetRequest(server, player, buf)
        );
        ServerPackets.receive(
            SERVER_ASSET_UPLOAD,
            (server, player, buf) -> handleAssetUpload(server, player, buf)
        );
        ServerPackets.receive(
            SERVER_SYNC_PREF,
            (server, player, buf) -> handleSyncPref(server, player, buf)
        );
        ServerPackets.receive(
            SERVER_ASSET_REPORT,
            (server, player, buf) -> handleAssetReport(server, player, buf)
        );
        ServerPackets.receive(
            SERVER_ASSET_REPORT_DELTA,
            (server, player, buf) -> handleAssetReportDelta(server, player, buf)
        );
        ServerPackets.receive(
            SERVER_MODEL_DELETE_REQUEST,
            (server, player, buf) -> handleModelDeleteRequest(server, player, buf)
        );
        ServerPackets.receive(
            SERVER_MODEL_DELETE_DECISION,
            (server, player, buf) -> handleModelDeleteDecision(server, player, buf)
        );
    }

    public static void sendServerLimits(ServerPlayer player, int assetMaxMb)
    {
        if (player == null)
        {
            return;
        }

        FriendlyByteBuf buf = PacketByteBufs.create();

        buf.writeInt(assetMaxMb);
        ServerPackets.send(player, CLIENT_SERVER_LIMITS, buf);
    }

    public static void sendAssetManifest(ServerPlayer player, MapType payload, boolean unchanged, long version)
    {
        if (player == null)
        {
            return;
        }

        ServerNetwork.sendCrushed(player, CLIENT_ASSET_MANIFEST, payload == null ? new MapType() : payload, (out) ->
        {
            out.writeBoolean(unchanged);
            out.writeLong(version);
        });
    }

    public static void sendAssetHint(ServerPlayer player, MapType payload)
    {
        if (player == null || payload == null)
        {
            return;
        }

        ServerNetwork.sendCrushed(player, CLIENT_ASSET_HINT, payload, null);
    }

    public static void sendAssetFileSlice(ServerPlayer player, byte[] slice, Consumer<FriendlyByteBuf> header)
    {
        if (player == null || slice == null)
        {
            return;
        }

        ServerNetwork.sendCrushed(player, CLIENT_ASSET_FILE, slice, header);
    }

    public static void sendAssetsChanged(ServerPlayer player)
    {
        if (player == null)
        {
            return;
        }

        ServerPackets.send(player, CLIENT_ASSETS_CHANGED, PacketByteBufs.create());
    }

    public static void sendModelDeleted(ServerPlayer player, String modelId)
    {
        if (player == null || modelId == null || modelId.isEmpty())
        {
            return;
        }

        FriendlyByteBuf buf = PacketByteBufs.create();

        buf.writeUtf(modelId);
        ServerPackets.send(player, CLIENT_MODEL_DELETED, buf);
    }

    private static void handleAssetResync(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        long clientVersion = buf.isReadable(8) ? buf.readLong() : -1L;

        CollabAssetSyncServer.handleAssetResync(server, player, clientVersion);
    }

    private static void handleAssetRequest(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (buf.readableBytes() < 4)
        {
            return;
        }

        int count = Math.min(buf.readInt(), 4096);
        List<String> paths = new ArrayList<>(Math.max(0, count));

        for (int i = 0; i < count && buf.isReadable(); i++)
        {
            paths.add(buf.readUtf());
        }

        CollabAssetSyncServer.handleAssetRequest(server, player, paths);
    }

    private static void handleAssetUpload(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        ServerNetwork.receiveCrushed(player, buf, (bytes, header) ->
        {
            if (bytes != null)
            {
                CollabAssetSyncServer.handleAssetUpload(server, player, bytes, header);
            }
        });
    }

    private static void handleSyncPref(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        boolean receive = !buf.isReadable(1) || buf.readBoolean();

        server.execute(() -> CollabAssetSyncServer.handleSyncPref(player, receive));
    }

    private static void handleAssetReport(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        ServerNetwork.receiveCrushed(player, buf, (bytes, header) ->
        {
            if (bytes != null)
            {
                CollabAssetSyncServer.handleAssetReport(server, player, bytes, false);
            }
        });
    }

    private static void handleAssetReportDelta(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        ServerNetwork.receiveCrushed(player, buf, (bytes, header) ->
        {
            if (bytes != null)
            {
                CollabAssetSyncServer.handleAssetReport(server, player, bytes, true);
            }
        });
    }

    private static void handleModelDeleteRequest(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        String modelId = buf.isReadable() ? buf.readUtf() : "";

        server.execute(() -> CollabAssetSyncServer.handleModelDeleteRequest(server, player, modelId));
    }

    private static void handleModelDeleteDecision(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (buf.readableBytes() < 9)
        {
            return;
        }

        long entryId = buf.readLong();
        boolean approve = buf.readBoolean();

        server.execute(() -> CollabAssetSyncServer.handleModelDeleteDecision(server, player, entryId, approve));
    }
}
