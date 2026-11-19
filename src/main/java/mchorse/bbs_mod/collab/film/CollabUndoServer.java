package mchorse.bbs_mod.collab.film;

import mchorse.bbs_mod.collab.network.CollabFilmNetwork;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import io.netty.buffer.Unpooled;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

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

        List<BaseValue> resolvedTargets = new ArrayList<>(changes.size());

        for (UndoChange change : changes)
        {
            BaseValue target = FilmPathResolver.resolveSyncTarget(film, change.path());

            resolvedTargets.add(target);

            if (!FilmPathResolver.isServerTracked(change.path()))
            {
                continue;
            }

            if (target == null)
            {
                rejectUndo(player, film, changes);

                return;
            }

            BaseType expected = DataStorageUtils.readFromBytes(change.preImage());
            BaseType actual = target.toData();

            if (!Objects.equals(expected, actual))
            {
                rejectUndo(player, film, changes);

                return;
            }
        }

        boolean dirty = false;

        for (int i = 0; i < changes.size(); i++)
        {
            UndoChange change = changes.get(i);
            BaseValue target = resolvedTargets.get(i);

            if (FilmPathResolver.isServerTracked(change.path()) && target != null)
            {
                BaseType next = DataStorageUtils.readFromBytes(change.postImage());

                if (next != null)
                {
                    target.fromData(next);
                    dirty = true;
                }
            }

            CollabFilmServer.broadcastFilmDataDelta(server, filmId, branch, change.path(), change.postImage(), player.getUUID());
        }

        if (dirty)
        {
            CollabFilmBranchBridge.setWorking(filmId, branch, film.toData().asMap());
            CollabFilmServer.scheduleFilmSave(server, filmId, branch);
        }
    }

    private static void rejectUndo(ServerPlayer player, Film film, List<UndoChange> changes)
    {
        List<byte[]> currentPayloads = new ArrayList<>(changes.size());
        int count = 0;

        for (UndoChange change : changes)
        {
            BaseValue target = FilmPathResolver.isServerTracked(change.path())
                ? FilmPathResolver.resolveSyncTarget(film, change.path())
                : null;
            byte[] data = target == null ? null : DataStorageUtils.writeToBytes(target.toData());

            currentPayloads.add(data);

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
            byte[] data = currentPayloads.get(i);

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
        player.sendSystemMessage(Component.translatable("bbs.collab.undo.rejected"));
    }

    private static byte[] readByteArray(FriendlyByteBuf buf)
    {
        int len = Math.max(0, buf.readInt());
        byte[] bytes = new byte[len];

        buf.readBytes(bytes);

        return bytes;
    }

    private CollabUndoServer()
    {}
}
