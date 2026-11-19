package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.sync.CollabAssetSyncServer;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.network.ServerNetwork;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Server-side network channels and handlers for collab asset sync, streaming sliced
 * asset transfers, peer inventory reporting, and server model deletion workflow.
 */
public final class CollabAssetNetwork
{
    public static final Identifier CLIENT_SERVER_LIMITS = new Identifier(BBSMod.MOD_ID, "collab_server_limits");
    public static final Identifier CLIENT_ASSET_MANIFEST = new Identifier(BBSMod.MOD_ID, "collab_asset_manifest");
    public static final Identifier CLIENT_ASSET_HINT = new Identifier(BBSMod.MOD_ID, "collab_asset_hint");
    public static final Identifier CLIENT_ASSET_FILE = new Identifier(BBSMod.MOD_ID, "collab_asset_file");
    public static final Identifier CLIENT_ASSETS_CHANGED = new Identifier(BBSMod.MOD_ID, "collab_assets_changed");
    public static final Identifier CLIENT_MODEL_DELETED = new Identifier(BBSMod.MOD_ID, "collab_model_deleted");

    public static final Identifier SERVER_ASSET_RESYNC = new Identifier(BBSMod.MOD_ID, "collab_asset_resync");
    public static final Identifier SERVER_ASSET_REQUEST = new Identifier(BBSMod.MOD_ID, "collab_asset_request");
    public static final Identifier SERVER_ASSET_UPLOAD = new Identifier(BBSMod.MOD_ID, "collab_asset_upload");
    public static final Identifier SERVER_SYNC_PREF = new Identifier(BBSMod.MOD_ID, "collab_sync_pref");
    public static final Identifier SERVER_ASSET_REPORT = new Identifier(BBSMod.MOD_ID, "collab_asset_report");
    public static final Identifier SERVER_ASSET_REPORT_DELTA = new Identifier(BBSMod.MOD_ID, "collab_asset_report_delta");
    public static final Identifier SERVER_MODEL_DELETE_REQUEST = new Identifier(BBSMod.MOD_ID, "collab_model_delete_request");
    public static final Identifier SERVER_MODEL_DELETE_DECISION = new Identifier(BBSMod.MOD_ID, "collab_model_delete_decision");

    private CollabAssetNetwork()
    {}

    public static void registerServer()
    {


        ServerPlayNetworking.registerGlobalReceiver(
            SERVER_ASSET_RESYNC,
            (server, player, handler, buf, responder) -> handleAssetResync(server, player, buf)
        );
        ServerPlayNetworking.registerGlobalReceiver(
            SERVER_ASSET_REQUEST,
            (server, player, handler, buf, responder) -> handleAssetRequest(server, player, buf)
        );
        ServerPlayNetworking.registerGlobalReceiver(
            SERVER_ASSET_UPLOAD,
            (server, player, handler, buf, responder) -> handleAssetUpload(server, player, buf)
        );
        ServerPlayNetworking.registerGlobalReceiver(
            SERVER_SYNC_PREF,
            (server, player, handler, buf, responder) -> handleSyncPref(server, player, buf)
        );
        ServerPlayNetworking.registerGlobalReceiver(
            SERVER_ASSET_REPORT,
            (server, player, handler, buf, responder) -> handleAssetReport(server, player, buf)
        );
        ServerPlayNetworking.registerGlobalReceiver(
            SERVER_ASSET_REPORT_DELTA,
            (server, player, handler, buf, responder) -> handleAssetReportDelta(server, player, buf)
        );
        ServerPlayNetworking.registerGlobalReceiver(
            SERVER_MODEL_DELETE_REQUEST,
            (server, player, handler, buf, responder) -> handleModelDeleteRequest(server, player, buf)
        );
        ServerPlayNetworking.registerGlobalReceiver(
            SERVER_MODEL_DELETE_DECISION,
            (server, player, handler, buf, responder) -> handleModelDeleteDecision(server, player, buf)
        );
    }

    public static void sendServerLimits(ServerPlayerEntity player, int assetMaxMb)
    {
        if (player == null)
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeInt(assetMaxMb);
        ServerPlayNetworking.send(player, CLIENT_SERVER_LIMITS, buf);
    }

    public static void sendAssetManifest(ServerPlayerEntity player, MapType payload, boolean unchanged, long version)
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

    public static void sendAssetHint(ServerPlayerEntity player, MapType payload)
    {
        if (player == null || payload == null)
        {
            return;
        }

        ServerNetwork.sendCrushed(player, CLIENT_ASSET_HINT, payload, null);
    }

    public static void sendAssetFileSlice(ServerPlayerEntity player, byte[] slice, Consumer<PacketByteBuf> header)
    {
        if (player == null || slice == null)
        {
            return;
        }

        ServerNetwork.sendCrushed(player, CLIENT_ASSET_FILE, slice, header);
    }

    public static void sendAssetsChanged(ServerPlayerEntity player)
    {
        if (player == null)
        {
            return;
        }

        ServerPlayNetworking.send(player, CLIENT_ASSETS_CHANGED, PacketByteBufs.create());
    }

    public static void sendModelDeleted(ServerPlayerEntity player, String modelId)
    {
        if (player == null || modelId == null || modelId.isEmpty())
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeString(modelId);
        ServerPlayNetworking.send(player, CLIENT_MODEL_DELETED, buf);
    }

    private static void handleAssetResync(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        long clientVersion = buf.isReadable(8) ? buf.readLong() : -1L;

        CollabAssetSyncServer.handleAssetResync(server, player, clientVersion);
    }

    private static void handleAssetRequest(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        if (buf.readableBytes() < 4)
        {
            return;
        }

        int count = Math.min(buf.readInt(), 4096);
        List<String> paths = new ArrayList<>(Math.max(0, count));

        for (int i = 0; i < count && buf.isReadable(); i++)
        {
            paths.add(buf.readString());
        }

        CollabAssetSyncServer.handleAssetRequest(server, player, paths);
    }

    private static void handleAssetUpload(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        ServerNetwork.receiveCrushed(player, buf, (bytes, header) ->
        {
            if (bytes != null)
            {
                CollabAssetSyncServer.handleAssetUpload(server, player, bytes, header);
            }
        });
    }

    private static void handleSyncPref(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        boolean receive = !buf.isReadable(1) || buf.readBoolean();

        server.execute(() -> CollabAssetSyncServer.handleSyncPref(player, receive));
    }

    private static void handleAssetReport(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        ServerNetwork.receiveCrushed(player, buf, (bytes, header) ->
        {
            if (bytes != null)
            {
                CollabAssetSyncServer.handleAssetReport(server, player, bytes, false);
            }
        });
    }

    private static void handleAssetReportDelta(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        ServerNetwork.receiveCrushed(player, buf, (bytes, header) ->
        {
            if (bytes != null)
            {
                CollabAssetSyncServer.handleAssetReport(server, player, bytes, true);
            }
        });
    }

    private static void handleModelDeleteRequest(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        String modelId = buf.isReadable() ? buf.readString() : "";

        server.execute(() -> CollabAssetSyncServer.handleModelDeleteRequest(server, player, modelId));
    }

    private static void handleModelDeleteDecision(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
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
