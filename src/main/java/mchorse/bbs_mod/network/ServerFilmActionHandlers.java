package mchorse.bbs_mod.network;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.ActionManager;
import mchorse.bbs_mod.actions.ActionPlayer;
import mchorse.bbs_mod.actions.ActionRecorder;
import mchorse.bbs_mod.actions.ActionState;
import mchorse.bbs_mod.actions.PlayerType;
import mchorse.bbs_mod.collab.coop.CoopSessionManager;
import mchorse.bbs_mod.collab.film.CollabFilmBranchBridge;
import mchorse.bbs_mod.collab.film.CollabFilmServer;
import mchorse.bbs_mod.collab.locks.AssetLockManager;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.network.ServerCrusherPool;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.EnumUtils;
import mchorse.bbs_mod.utils.PermissionUtils;
import mchorse.bbs_mod.utils.clips.Clips;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.ArrayList;
import java.util.List;

/**
 * Server-side film playback, recording, pause, and live action-sync packet handlers
 * extracted from {@link ServerNetwork}.
 */
final class ServerFilmActionHandlers
{
    private ServerFilmActionHandlers()
    {}

    static void handleActionRecording(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        if (!PermissionUtils.arePanelsAllowed(server, player) || !BbsOpManager.canEdit(player, BbsOpDomain.RECORD))
        {
            server.execute(() -> BBSMod.getActions().stopRecording(player));

            return;
        }

        String filmId = buf.readString();
        int replayId = buf.readInt();
        int tick = buf.readInt();
        int countdown = buf.readInt();
        boolean recording = buf.readBoolean();
        boolean ropes = buf.readBoolean();
        boolean orbs = buf.readBoolean();

        server.execute(() ->
        {
            if (!AssetLockManager.canEdit(player, AssetLockType.FILM, filmId))
            {
                BBSMod.getActions().stopRecording(player);
                AssetLockManager.notifyLocked(server, player, AssetLockType.FILM);

                return;
            }

            if (recording)
            {
                Film film = CollabFilmServer.getWorkingFilm(filmId, CollabFilmBranchBridge.branchOf(filmId, player.getUuid()));

                if (film != null)
                {
                    BBSMod.getActions().startRecording(film, player, 0, countdown, replayId);

                    ActionRecorder started = BBSMod.getActions().getRecorder(player);

                    if (ropes && started != null)
                    {
                        started.showBobbersAsRopes();
                    }

                    if (orbs && started != null)
                    {
                        started.showOrbsAsReplays();
                    }
                }
            }
            else
            {
                ActionRecorder recorder = BBSMod.getActions().stopRecording(player);

                if (recorder == null)
                {
                    return;
                }

                Clips clips = recorder.composeClips();

                /* In a co-op take they are merged with the take of the player when the session ends */
                if (CoopSessionManager.keepRecordedActions(player, filmId, tick, clips))
                {
                    return;
                }

                ServerNetwork.sendRecordedActions(player, filmId, replayId, tick, clips);
            }
        });
    }

    /** A client started or ended a capture: from then on it is told what happens to the mobs around the player. */
    static void handleMobCapture(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        boolean running = buf.readBoolean();
        boolean births = buf.readBoolean();
        boolean allowed = PermissionUtils.arePanelsAllowed(server, player) && BbsOpManager.canEdit(player, BbsOpDomain.RECORD);

        server.execute(() ->
        {
            if (running && allowed)
            {
                BBSMod.getActions().startCapture(player, births);
            }
            else
            {
                BBSMod.getActions().stopCapture(player.getUuid());
            }
        });
    }

    static void handleToggleFilm(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        if (!PermissionUtils.arePanelsAllowed(server, player) || !BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            return;
        }

        String filmId = buf.readString();
        boolean withCamera = buf.readBoolean();

        server.execute(() ->
        {
            if (!AssetLockManager.canEdit(player, AssetLockType.FILM, filmId))
            {
                AssetLockManager.notifyLocked(server, player, AssetLockType.FILM);

                return;
            }

            ActionPlayer actionPlayer = BBSMod.getActions().getPlayer(filmId);

            if (actionPlayer != null)
            {
                BBSMod.getActions().stop(filmId);

                for (ServerPlayerEntity otherPlayer : server.getPlayerManager().getPlayerList())
                {
                    ServerNetwork.sendStopFilm(otherPlayer, filmId);
                }
            }
            else
            {
                ServerNetwork.sendPlayFilm(player, (ServerWorld) player.getEntityWorld(), filmId, withCamera);
            }
        });
    }

    static void handleActionControl(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        if (!PermissionUtils.arePanelsAllowed(server, player) || !BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            return;
        }

        ActionManager actions = BBSMod.getActions();
        String filmId = buf.readString();
        ActionState state = EnumUtils.getValue(buf.readByte(), ActionState.values(), ActionState.STOP);
        int tick = buf.readInt();

        server.execute(() ->
        {
            if (!AssetLockManager.canEdit(player, AssetLockType.FILM, filmId))
            {
                AssetLockManager.notifyLocked(server, player, AssetLockType.FILM);

                return;
            }

            if (state == ActionState.SEEK)
            {
                ActionPlayer actionPlayer = actions.getPlayer(filmId);

                if (actionPlayer != null)
                {
                    actionPlayer.goTo(tick);
                }
            }
            else if (state == ActionState.PLAY)
            {
                ActionPlayer actionPlayer = actions.getPlayer(filmId);

                if (actionPlayer != null)
                {
                    actionPlayer.goTo(tick);
                    actionPlayer.playing = true;
                }
            }
            else if (state == ActionState.PAUSE)
            {
                ActionPlayer actionPlayer = actions.getPlayer(filmId);

                if (actionPlayer != null)
                {
                    actionPlayer.goTo(tick);
                    actionPlayer.playing = false;
                }
            }
            else if (state == ActionState.RESTORE)
            {
                actions.restoreDamage((ServerWorld) player.getEntityWorld());
            }
            else if (state == ActionState.RESTART)
            {
                ActionPlayer actionPlayer = actions.getPlayer(filmId);

                if (actionPlayer == null)
                {
                    Film film = BBSMod.getFilms().load(filmId);

                    if (film != null)
                    {
                        actionPlayer = actions.play(player, (ServerWorld) player.getEntityWorld(), film, tick, PlayerType.FILM_EDITOR);
                    }
                }
                else
                {
                    actions.stop(filmId);

                    actionPlayer = actions.play(player, (ServerWorld) player.getEntityWorld(), actionPlayer.film, tick, PlayerType.FILM_EDITOR);
                }

                if (actionPlayer != null)
                {
                    actionPlayer.syncing = true;
                    actionPlayer.playing = false;

                    if (tick == 0)
                    {
                        actionPlayer.goTo(-1, 0);
                    }
                    else
                    {
                        actionPlayer.goTo(0, tick);
                    }
                }

                ServerNetwork.sendStopFilm(player, filmId);
            }
            else if (state == ActionState.STOP)
            {
                actions.stop(filmId);
            }
        });
    }

    static void handleSyncData(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        if (!PermissionUtils.arePanelsAllowed(server, player) || !BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            return;
        }

        ServerCrusherPool.get(player.getUuid()).receive(buf, (bytes, packetByteBuf) ->
        {
            String filmId = packetByteBuf.readString();
            List<String> path = new ArrayList<>();

            for (int i = 0, c = packetByteBuf.readInt(); i < c; i++)
            {
                path.add(packetByteBuf.readString());
            }

            BaseType data = DataStorageUtils.readFromBytes(bytes);

            server.execute(() ->
            {
                if (!AssetLockManager.canEdit(player, AssetLockType.FILM, filmId))
                {
                    AssetLockManager.notifyLocked(server, player, AssetLockType.FILM);

                    return;
                }

                BBSMod.getActions().syncData(filmId, new DataPath(path), data);
            });
        });
    }

    static void handlePauseFilmPacket(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        if (!PermissionUtils.arePanelsAllowed(server, player) || !BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            return;
        }

        String filmId = buf.readString();
        ActionPlayer actionPlayer = BBSMod.getActions().getPlayer(filmId);

        if (actionPlayer != null)
        {
            actionPlayer.toggle();
        }

        for (ServerPlayerEntity playerEntity : server.getPlayerManager().getPlayerList())
        {
            ServerNetwork.sendPauseFilm(playerEntity, filmId);
        }
    }
}
