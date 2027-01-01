package mchorse.bbs_mod.collab.sync;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.behaviors.BehaviorType;
import mchorse.bbs_mod.collab.locks.AssetLockManager;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.locks.AssetTombstones;
import mchorse.bbs_mod.collab.network.CollabAssetNetwork;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;
import mchorse.bbs_mod.collab.utils.AssetPaths;
import mchorse.bbs_mod.collab.utils.ModelPathUtils;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.platform.Notices;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * Handles sliced client-to-server asset uploads with domain, lock, tombstone,
 * SHA-1 verification, CAS modification-time protection, and push hints.
 */
final class CollabAssetUploadServer
{
    private static final long STALE_UPLOAD_MS = 10L * 60L * 1000L;

    private static final Object UPLOAD_CAS_LOCK = new Object();
    private static final ConcurrentHashMap<String, PendingUpload> PENDING_UPLOADS = new ConcurrentHashMap<>();

    private CollabAssetUploadServer()
    {}

    static void handleUpload(MinecraftServer server, ServerPlayer player, byte[] slice, FriendlyByteBuf header)
    {
        if (server == null || player == null || slice == null || header == null || !header.isReadable())
        {
            return;
        }

        String relPath = header.readUtf();
        int seq = header.readInt();
        int totalSlices = header.readInt();
        long totalSize = header.readLong();
        String expectedSha1 = header.readUtf();
        long clientMtime = header.isReadable(8) ? header.readLong() : 0L;
        long baseMtime = header.isReadable(8) ? header.readLong() : 0L;

        if (!AssetPaths.isSafeRelative(relPath) || AssetPaths.isTransferTemp(relPath) || totalSlices <= 0 || seq < 0 || seq >= totalSlices || totalSize < 0L)
        {
            return;
        }

        long maxBytes = CollabAssetSyncServer.getMaxAssetBytes();

        if (maxBytes > 0L && totalSize > maxBytes)
        {
            return;
        }

        String modelId = ModelPathUtils.extractModelId(relPath);
        boolean permOk = BbsOpManager.canEdit(player, BbsOpDomain.UPLOAD)
            && BbsOpManager.canEdit(player, requiredUploadDomain(relPath));
        boolean tombstoneOk = modelId == null || !AssetTombstones.isTombstoned(modelId);
        boolean lockOk = modelId == null || AssetLockManager.canEdit(player, AssetLockType.MODEL, modelId);

        if (!permOk || !tombstoneOk || !lockOk)
        {
            if (seq == 0)
            {
                server.execute(() -> Notices.chat(player, Component.translatable("bbs.collab.assets.upload_rejected", relPath)));
            }

            return;
        }

        String uploadKey = player.getUUID() + "|" + relPath;

        CollabAssetSyncServer.WRITE_EXECUTOR.execute(() -> processSlice(server, player, uploadKey, relPath, seq, totalSlices, totalSize, expectedSha1, clientMtime, baseMtime, slice));
    }

    static void purgePlayer(UUID playerId)
    {
        PENDING_UPLOADS.entrySet().removeIf((entry) ->
        {
            if (playerId.equals(entry.getValue().owner))
            {
                closeQuietly(entry.getValue());

                return true;
            }

            return false;
        });
    }

    static void purgeStaleTemps()
    {
        File assetsFolder = BBSMod.getAssetsFolder();

        if (assetsFolder == null || !assetsFolder.exists())
        {
            return;
        }

        CollabAssetSyncServer.IO_EXECUTOR.execute(() ->
        {
            long cutoff = System.currentTimeMillis() - STALE_UPLOAD_MS;

            try (Stream<Path> walk = Files.walk(assetsFolder.toPath()))
            {
                walk.filter(Files::isRegularFile)
                    .filter((p) -> p.getFileName().toString().endsWith(AssetPaths.UPLOAD_TEMP_SUFFIX))
                    .forEach((p) ->
                    {
                        try
                        {
                            if (Files.getLastModifiedTime(p).toMillis() < cutoff)
                            {
                                Files.deleteIfExists(p);
                            }
                        }
                        catch (Exception ignored)
                        {}
                    });
            }
            catch (Exception ignored)
            {}
        });
    }

    static void reset()
    {
        for (PendingUpload pending : PENDING_UPLOADS.values())
        {
            closeQuietly(pending);
        }

        PENDING_UPLOADS.clear();
    }

    private static void processSlice(MinecraftServer server, ServerPlayer player, String uploadKey, String relPath, int seq, int totalSlices, long totalSize, String expectedSha1, long clientMtime, long baseMtime, byte[] slice)
    {
        File assetsFolder = BBSMod.getAssetsFolder();

        if (assetsFolder == null)
        {
            return;
        }

        Path dest = AssetPaths.resolveSafe(assetsFolder, relPath);

        if (dest == null)
        {
            return;
        }

        try
        {
            if (seq == 0)
            {
                closeQuietly(PENDING_UPLOADS.remove(uploadKey));
                AssetUploadTransfer transfer = new AssetUploadTransfer(dest, player.getUUID(), totalSlices, totalSize, CollabAssetSyncServer.getMaxAssetBytes());
                PENDING_UPLOADS.put(uploadKey, new PendingUpload(player.getUUID(), transfer, expectedSha1, clientMtime, baseMtime));
            }

            PendingUpload pending = PENDING_UPLOADS.get(uploadKey);

            if (pending == null)
            {
                return;
            }

            if (!Objects.equals(pending.sha1, expectedSha1) || pending.clientMtime != clientMtime || pending.baseMtime != baseMtime)
            {
                throw new IOException("Upload metadata changed between slices");
            }

            if (!pending.transfer.append(seq, totalSlices, totalSize, slice))
            {
                return;
            }

            try
            {
                finalizeUpload(server, player, pending.transfer.getTemporary(), dest, relPath, totalSize, pending.sha1, pending.clientMtime, pending.baseMtime);
            }
            finally
            {
                closeQuietly(PENDING_UPLOADS.remove(uploadKey));
            }
        }
        catch (Exception e)
        {
            closeQuietly(PENDING_UPLOADS.remove(uploadKey));
        }
    }

    private static void finalizeUpload(MinecraftServer server, ServerPlayer player, Path tmp, Path dest, String relPath, long totalSize, String expectedSha1, long clientMtime, long baseMtime) throws IOException
    {
        if (Files.size(tmp) != totalSize)
        {
            Files.deleteIfExists(tmp);

            return;
        }

        String actualSha1 = AssetHashCache.sha1OfFile(tmp);

        if (expectedSha1 != null && !expectedSha1.isEmpty() && !expectedSha1.equalsIgnoreCase(actualSha1))
        {
            Files.deleteIfExists(tmp);

            return;
        }

        synchronized (UPLOAD_CAS_LOCK)
        {
            if (Files.isRegularFile(dest) && baseMtime > 0L && Files.getLastModifiedTime(dest).toMillis() > baseMtime)
            {
                Files.deleteIfExists(tmp);

                return;
            }

            Files.createDirectories(dest.getParent());

            if (clientMtime > 0L)
            {
                try
                {
                    Files.setLastModifiedTime(tmp, FileTime.fromMillis(clientMtime));
                }
                catch (IOException ignored)
                {}
            }

            try
            {
                Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            }
            catch (Exception e)
            {
                Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING);
            }
        }

        CollabAssetSyncServer.HASH_CACHE.putKnown(dest, actualSha1);
        CollabAssetSyncServer.MANIFEST_VERSION.incrementAndGet();

        long finalSize = Files.size(dest);
        long finalMtime = Files.getLastModifiedTime(dest).toMillis();

        server.execute(() -> onUploadCommitted(server, player, relPath, actualSha1, finalSize, finalMtime));
    }

    private static void onUploadCommitted(MinecraftServer server, ServerPlayer uploader, String relPath, String sha1, long size, long mtime)
    {
        CollabAssetSyncServer.OWNED_ASSETS.computeIfAbsent(uploader.getUUID(), (id) -> new HashMap<>()).put(relPath, sha1);

        MapType hintPayload = new MapType();
        MapType entry = new MapType();

        entry.putString("sha1", sha1);
        entry.putLong("size", size);
        entry.putLong("mtime", mtime);
        hintPayload.put(relPath, entry);

        for (ServerPlayer other : server.getPlayerList().getPlayers())
        {
            if (other == uploader)
            {
                continue;
            }

            Boolean wantsPush = CollabAssetSyncServer.RECEIVE_PUSH.get(other.getUUID());

            if (wantsPush == null || wantsPush)
            {
                if (!sha1.equalsIgnoreCase(CollabAssetSyncServer.getOwnedSha1(other.getUUID(), relPath)))
                {
                    CollabAssetNetwork.sendAssetHint(other, hintPayload);
                }
            }
            else
            {
                CollabAssetNetwork.sendAssetsChanged(other);
            }
        }

        if (AssetPaths.isPublishable(relPath) && !ModelPathUtils.isSkinPath(relPath))
        {
            String modelId = relPath.startsWith("models/") ? ModelPathUtils.extractModelId(relPath) : null;
            String item = modelId != null ? modelId : relPath;

            CollabAssetSyncServer.recordBehaviorDebounced(server, uploader, BehaviorType.UPLOAD.id, BehaviorType.SUB_UPLOAD_MODELS, Collections.singletonList(item));
        }
    }

    /** What a player must be able to edit to upload this file, besides {@link BbsOpDomain#UPLOAD}. */
    static BbsOpDomain requiredUploadDomain(String relPath)
    {
        if (relPath.startsWith("textures/"))
        {
            return BbsOpDomain.TEXTURES;
        }

        if (relPath.startsWith("audio/") || relPath.startsWith("sounds/"))
        {
            return BbsOpDomain.AUDIO;
        }

        if (relPath.startsWith("particles/"))
        {
            return BbsOpDomain.PARTICLES;
        }

        return BbsOpDomain.MODEL_EDITOR;
    }

    private static void closeQuietly(PendingUpload pending)
    {
        if (pending == null)
        {
            return;
        }

        try
        {
            pending.transfer.close();
        }
        catch (Exception ignored)
        {}
    }

    private record PendingUpload(UUID owner, AssetUploadTransfer transfer, String sha1, long clientMtime, long baseMtime)
    {}
}
