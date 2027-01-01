package mchorse.bbs_mod.collab.film;

import mchorse.bbs_mod.collab.network.CollabFilmNetwork;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.platform.Notices;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Optimistic concurrency guard for collaborative undo/redo packets: checks each touched
 * subtree's expected pre-image against the authoritative server film before accepting and
 * broadcasting the rollback.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CollabUndoServer
{
    public record UndoChange(List<String> path, byte[] postImage, byte[] preImage)
    {}

    public static void handleUndoSync(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (!BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            return;
        }

        String filmId = buf.readUtf();
        String sentBranch = buf.readUtf(80);
        int count = Math.max(0, Math.min(buf.readInt(), 256));
        List<UndoChange> changes = new ArrayList<>(count);

        for (int i = 0; i < count; i++)
        {
            int pathLen = Math.max(0, Math.min(buf.readInt(), 64));
            List<String> path = new ArrayList<>(pathLen);

            for (int p = 0; p < pathLen; p++)
            {
                path.add(buf.readUtf());
            }

            byte[] postImage = readByteArray(buf);
            byte[] preImage = readByteArray(buf);

            changes.add(new UndoChange(path, postImage, preImage));
        }

        server.execute(() -> applyUndoSync(server, player, filmId, sentBranch, changes));
    }

    private static void applyUndoSync(MinecraftServer server, ServerPlayer player, String filmId, String sentBranch, List<UndoChange> changes)
    {
        String branch = CollabFilmBranchBridge.branchOf(filmId, player.getUUID());

        if (sentBranch != null && !sentBranch.isEmpty() && !sentBranch.equals(branch))
        {
            return;
        }

        if (!CollabFilmWriteGuard.canWrite(player, filmId, branch))
        {
            return;
        }

        Film film = CollabFilmServer.getWorkingFilm(filmId, branch);

        if (film == null)
        {
            return;
        }

        UUID playerId = player.getUUID();
        List<UndoChange> conflicts = new ArrayList<>();

        /* Only what another player changed is compared: anywhere else a difference is the server lagging behind */
        for (UndoChange change : changes)
        {
            List<String> relative = FilmSyncPaths.relative(change.path(), filmId);

            if (relative.isEmpty() || !FilmSyncPaths.isServerTracked(change.path())
                || !CollabFilmLiveEdits.isChangedByOther(filmId, branch, relative, playerId))
            {
                continue;
            }

            BaseValue target = FilmPathResolver.resolveValue(film, change.path());

            if (target == null || !Objects.equals(DataStorageUtils.readFromBytes(change.preImage()), target.toData()))
            {
                conflicts.add(change);
            }
        }

        if (!conflicts.isEmpty())
        {
            rejectUndo(player, film, changes, conflicts);

            return;
        }

        for (UndoChange change : changes)
        {
            List<String> relative = FilmSyncPaths.relative(change.path(), filmId);

            /* A whole film can't be compared, so it is left alone once somebody else changed it */
            boolean overwrites = relative.isEmpty() && CollabFilmLiveEdits.isChangedByOther(filmId, branch, relative, playerId);

            if (FilmSyncPaths.isServerTracked(change.path()) && !overwrites)
            {
                BaseType next = DataStorageUtils.readFromBytes(change.postImage());

                if (next != null)
                {
                    CollabFilmLiveEdits.apply(filmId, branch, change.path(), next);
                    CollabFilmLiveEdits.record(filmId, branch, relative, playerId);
                }
            }

            CollabFilmServer.broadcastFilmDataDelta(server, filmId, branch, change.path(), change.postImage(), playerId);
        }
    }

    /** Puts the player back where they were before the undo, except for the changed parts, which get what the server has */
    private static void rejectUndo(ServerPlayer player, Film film, List<UndoChange> changes, List<UndoChange> conflicts)
    {
        List<byte[]> payloads = new ArrayList<>(changes.size());
        int count = 0;

        for (UndoChange change : changes)
        {
            byte[] data = change.preImage();

            if (conflicts.contains(change))
            {
                BaseValue target = FilmPathResolver.resolveValue(film, change.path());

                data = target == null ? null : DataStorageUtils.writeToBytes(target.toData());
            }

            payloads.add(data);

            if (data != null)
            {
                count += 1;
            }
        }

        FriendlyByteBuf out = new FriendlyByteBuf(Unpooled.buffer());

        out.writeUtf(film.getId());
        out.writeInt(count);

        for (int i = 0; i < changes.size(); i++)
        {
            byte[] data = payloads.get(i);

            if (data == null)
            {
                continue;
            }

            List<String> path = changes.get(i).path();

            out.writeInt(path.size());

            for (String segment : path)
            {
                out.writeUtf(segment);
            }

            out.writeInt(data.length);
            out.writeBytes(data);
        }

        byte[] fullPayload = new byte[out.readableBytes()];

        out.readBytes(fullPayload);
        CollabFilmNetwork.sendCompressed(player, CollabFilmNetwork.CLIENT_UNDO_REJECTED, fullPayload, null);
        Notices.chat(player, Component.translatable("bbs.collab.undo.rejected"));
    }

    private static byte[] readByteArray(FriendlyByteBuf buf)
    {
        int len = Math.max(0, buf.readInt());

        /* Checked before the array is made: the length comes from the client */
        if (len > buf.readableBytes())
        {
            throw new DecoderException("Undo data of " + len + " bytes is longer than its packet");
        }

        byte[] bytes = new byte[len];

        buf.readBytes(bytes);

        return bytes;
    }

    private CollabUndoServer()
    {}
}
