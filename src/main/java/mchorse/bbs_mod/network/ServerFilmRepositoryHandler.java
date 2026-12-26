package mchorse.bbs_mod.network;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.api.events.FilmLoadEvent;
import mchorse.bbs_mod.api.events.FilmRepositoryRequestEvent;
import mchorse.bbs_mod.collab.behaviors.BehaviorLogManager;
import mchorse.bbs_mod.collab.behaviors.BehaviorType;
import mchorse.bbs_mod.collab.commits.FilmLoadContext;
import mchorse.bbs_mod.collab.film.CollabFilmBranchBridge;
import mchorse.bbs_mod.collab.film.CollabFilmServer;
import mchorse.bbs_mod.collab.film.CollabFilmWriteGuard;
import mchorse.bbs_mod.collab.locks.AssetLockManager;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.network.CollabCommitNetwork;
import mchorse.bbs_mod.collab.network.ServerCrusherPool;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;
import mchorse.bbs_mod.collab.utils.AssetPaths;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.ByteType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmManager;
import mchorse.bbs_mod.utils.PermissionUtils;
import mchorse.bbs_mod.utils.manager.BackupPolicy;
import mchorse.bbs_mod.utils.repos.RepositoryOperation;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.HashMap;
import java.util.Map;

/**
 * Server-side film repository CRUD packet handler extracted from {@link ServerNetwork}.
 */
final class ServerFilmRepositoryHandler
{
    private ServerFilmRepositoryHandler()
    {}

    static void handleManagerDataPacket(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        ServerCrusherPool.get(player.getUuid()).receive(buf, (bytes, packetByteBuf) ->
        {
            MapType data = (MapType) DataStorageUtils.readFromBytes(bytes);
            int callbackId = packetByteBuf.readInt();
            int opOrdinal = packetByteBuf.readInt();

            if (opOrdinal < 0 || opOrdinal >= RepositoryOperation.values().length)
            {
                return;
            }

            RepositoryOperation op = RepositoryOperation.values()[opOrdinal];
            FilmManager films = BBSMod.getFilms();

            if (op != RepositoryOperation.LOAD && op != RepositoryOperation.KEYS && op != RepositoryOperation.LIST_BACKUPS)
            {
                if (!checkWriteAccess(server, player, films, op, data, callbackId))
                {
                    return;
                }
            }

            if (op == RepositoryOperation.LOAD)
            {
                handleLoad(player, films, data, callbackId, op);
            }
            else if (op == RepositoryOperation.SAVE)
            {
                handleSave(server, player, films, data, callbackId, op);
            }
            else if (op == RepositoryOperation.RENAME)
            {
                String from = data.getString("from");
                String to = data.getString("to");
                boolean renamed = films.rename(from, to);

                if (renamed)
                {
                    AssetLockManager.rename(server, AssetLockType.FILM, from, to);
                    CollabFilmServer.markFilmRenamed(server, from, to, player.getUuid());
                    CollabFilmServer.broadcastFilmListChanged(server, player.getUuid());
                }

                if (callbackId >= 0) ServerNetwork.sendManagerData(player, callbackId, op, new ByteType(renamed));
            }
            else if (op == RepositoryOperation.DELETE)
            {
                String id = data.getString("id");
                boolean deleted = films.delete(id);

                if (deleted)
                {
                    AssetLockManager.removeForAsset(server, AssetLockType.FILM, id);
                    CollabFilmServer.markFilmDeleted(server, id, player.getUuid());
                    CollabFilmServer.broadcastFilmListChanged(server, player.getUuid());
                }

                if (callbackId >= 0) ServerNetwork.sendManagerData(player, callbackId, op, new ByteType(deleted));
            }
            else if (op == RepositoryOperation.KEYS)
            {
                ListType list = DataStorageUtils.stringListToData(films.getKeys());

                ServerNetwork.sendManagerData(player, callbackId, op, list);
            }
            else if (op == RepositoryOperation.ADD_FOLDER)
            {
                boolean added = films.addFolder(data.getString("folder"));

                if (added)
                {
                    CollabFilmServer.broadcastFilmListChanged(server, player.getUuid());
                }

                ServerNetwork.sendManagerData(player, callbackId, op, new ByteType(added));
            }
            else if (op == RepositoryOperation.RENAME_FOLDER)
            {
                String from = data.getString("from");
                String to = data.getString("to");
                Map<String, String> moved = filmsMovedWithFolder(films, from, to);
                boolean renamed = films.renameFolder(from, to);

                if (renamed)
                {
                    AssetLockManager.renamePrefix(server, AssetLockType.FILM, from, to);

                    /* Their commits, branches and unsaved edits are kept by film id, which changed with the folder */
                    moved.forEach((oldId, newId) -> CollabFilmServer.markFilmRenamed(server, oldId, newId, player.getUuid()));
                    CollabFilmServer.broadcastFilmListChanged(server, player.getUuid());
                }

                ServerNetwork.sendManagerData(player, callbackId, op, new ByteType(renamed));
            }
            else if (op == RepositoryOperation.DELETE_FOLDER)
            {
                boolean deleted = films.deleteFolder(data.getString("folder"));

                if (deleted)
                {
                    CollabFilmServer.broadcastFilmListChanged(server, player.getUuid());
                }

                ServerNetwork.sendManagerData(player, callbackId, op, new ByteType(deleted));
            }
            else if (op == RepositoryOperation.LIST_BACKUPS)
            {
                handleListBackups(player, films, data, callbackId, op);
            }
            else if (op == RepositoryOperation.LOAD_BACKUP)
            {
                handleLoadBackup(player, films, data, callbackId, op);
            }
        });
    }

    /** The films that are inside a folder, from the id they have to the one they get when it is renamed. */
    private static Map<String, String> filmsMovedWithFolder(FilmManager films, String from, String to)
    {
        String oldPrefix = from.endsWith("/") ? from : from + "/";
        String newPrefix = to.endsWith("/") ? to : to + "/";
        Map<String, String> moved = new HashMap<>();

        for (String id : films.getKeys())
        {
            /* The ids that end with a slash are folders with no films */
            if (id.startsWith(oldPrefix) && !id.endsWith("/"))
            {
                moved.put(id, newPrefix + id.substring(oldPrefix.length()));
            }
        }

        return moved;
    }

    /** Whether the id of a film or a folder stays inside the films folder. */
    private static boolean isInsideFilms(String id)
    {
        String path = id.endsWith("/") ? id.substring(0, id.length() - 1) : id;

        return AssetPaths.isSafeRelative(path);
    }

    private static boolean checkWriteAccess(
        MinecraftServer server,
        ServerPlayerEntity player,
        FilmManager films,
        RepositoryOperation op,
        MapType data,
        int callbackId
    )
    {
        if (!PermissionUtils.arePanelsAllowed(server, player) || !BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            if (callbackId >= 0)
            {
                ServerNetwork.sendManagerData(player, callbackId, op, new ByteType(false));
            }

            return false;
        }

        String source = switch (op)
        {
            case RENAME, RENAME_FOLDER -> data.getString("from");
            case ADD_FOLDER, DELETE_FOLDER -> data.getString("folder");
            default -> data.getString("id");
        };
        String destination = op == RepositoryOperation.RENAME || op == RepositoryOperation.RENAME_FOLDER ? data.getString("to") : source;
        boolean folderWrite = op == RepositoryOperation.RENAME_FOLDER || op == RepositoryOperation.DELETE_FOLDER;

        if (!isInsideFilms(source) || !isInsideFilms(destination))
        {
            if (callbackId >= 0)
            {
                ServerNetwork.sendManagerData(player, callbackId, op, new ByteType(false));
            }

            return false;
        }

        boolean lockAllowed = folderWrite
            ? AssetLockManager.canWriteFilmFolder(player, source, films.getKeys()) && CollabFilmWriteGuard.canWriteFolder(player, source)
            : (op == RepositoryOperation.ADD_FOLDER
                || (AssetLockManager.canEdit(player, AssetLockType.FILM, source)
                    && (destination.equals(source) || AssetLockManager.canEdit(player, AssetLockType.FILM, destination))));

        if (!lockAllowed || CollabFilmWriteGuard.isExtraLocked(source, CollabFilmBranchBridge.branchOf(source, player.getUuid())))
        {
            if (!lockAllowed)
            {
                AssetLockManager.notifyLocked(server, player, AssetLockType.FILM);
            }

            if (callbackId >= 0)
            {
                ServerNetwork.sendManagerData(player, callbackId, op, new ByteType(false));
            }

            return false;
        }

        FilmRepositoryRequestEvent event = new FilmRepositoryRequestEvent(films, player.getUuid(), op, source, destination);

        BBSMod.events.post(event);

        if (event.isRejected())
        {
            if (callbackId >= 0)
            {
                ServerNetwork.sendManagerData(player, callbackId, op, new ByteType(false));
            }

            return false;
        }

        return true;
    }

    private static void handleLoad(ServerPlayerEntity player, FilmManager films, MapType data, int callbackId, RepositoryOperation op)
    {
        String id = data.getString("id");
        Film film;

        FilmLoadContext.set(player);

        try
        {
            film = films.load(id);
        }
        finally
        {
            FilmLoadContext.clear();
        }

        if (film == null)
        {
            ServerNetwork.sendManagerData(player, callbackId, op, new IntType(0));
        }
        else
        {
            MapType loaded = film.toData().asMap();

            loaded.putString(FilmLoadEvent.LOADED_ID, film.getId());
            CollabCommitNetwork.markBranchStateDelivered(player, id, CollabFilmBranchBridge.branchOf(id, player.getUuid()));
            ServerNetwork.sendManagerData(player, callbackId, op, loaded);
        }
    }

    private static void handleSave(
        MinecraftServer server,
        ServerPlayerEntity player,
        FilmManager films,
        MapType data,
        int callbackId,
        RepositoryOperation op
    )
    {
        String id = data.getString("id");
        MapType filmData = data.getMap("data");
        boolean saved;

        FilmLoadContext.set(player);

        try
        {
            saved = films.save(id, filmData);
        }
        finally
        {
            FilmLoadContext.clear();
        }

        if (saved)
        {
            CollabFilmServer.unmarkFilmDeleted(id);
            BehaviorLogManager.record(player, BehaviorType.EDIT.id, BehaviorType.SUB_EDIT_FILM, id, null, null);

            String branch = CollabFilmBranchBridge.branchOf(id, player.getUuid());

            CollabFilmServer.onAuthoritativeSave(id, branch, filmData);
            CollabCommitNetwork.commitAfterSave(server, player, id, branch, filmData);
            CollabFilmServer.broadcastFilmSaved(server, id, branch, filmData, player.getUuid());
            CollabFilmServer.broadcastFilmListChanged(server, player.getUuid());
        }

        if (callbackId >= 0)
        {
            ServerNetwork.sendManagerData(player, callbackId, op, new ByteType(saved));
        }
    }

    private static void handleListBackups(ServerPlayerEntity player, FilmManager films, MapType data, int callbackId, RepositoryOperation op)
    {
        String id = data.getString("id");
        ListType list = new ListType();

        for (BackupPolicy.BackupEntry entry : films.listBackups(id))
        {
            MapType item = new MapType();

            item.putString("file", entry.fileName());
            item.putLong("timestamp", entry.timestampMs());
            item.putLong("size", entry.sizeBytes());
            list.add(item);
        }

        if (callbackId >= 0)
        {
            ServerNetwork.sendManagerData(player, callbackId, op, list);
        }
    }

    private static void handleLoadBackup(ServerPlayerEntity player, FilmManager films, MapType data, int callbackId, RepositoryOperation op)
    {
        String id = data.getString("id");
        String fileName = data.getString("file");

        films.createSafetyBackup(id);

        MapType loaded = films.loadBackup(id, fileName);

        if (callbackId >= 0)
        {
            ServerNetwork.sendManagerData(player, callbackId, op, loaded == null ? new IntType(0) : loaded);
        }
    }
}
