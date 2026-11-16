package mchorse.bbs_mod.collab.film;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.clips.Clip;

import java.util.ArrayList;
import java.util.List;

/**
 * Coordinates single-replay recording baselines and delta uploads so live action/keyframe
 * takes merge cleanly into shared server state without overwriting peer edits on other tracks.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CollabRecordingSync
{
    private static final long POST_RECORD_SAVE_SUPPRESS_MS = 2000L;

    private static volatile boolean recordingSessionActive;
    private static volatile long suppressFullSaveUntil;

    public static boolean isRecordingSessionActive()
    {
        return recordingSessionActive;
    }

    public static boolean shouldSuppressFullFilmSaveAfterRecording()
    {
        return System.currentTimeMillis() < suppressFullSaveUntil;
    }

    public static void beginSession(Film film)
    {
        recordingSessionActive = true;

        if (CollabFilmClientNetwork.isConnected() && film != null && film.getId() != null && !film.getId().isEmpty())
        {
            CollabFilmClientNetwork.sendRecordingBaselineSnapshot(film.getId(), film);
        }
    }

    public static void finishSession(Film film, Replay replay)
    {
        recordingSessionActive = false;

        if (!CollabFilmClientNetwork.isConnected() || film == null || replay == null || film.getId() == null || film.getId().isEmpty())
        {
            return;
        }

        int replayIndex = film.replays.getList().indexOf(replay);

        if (replayIndex < 0)
        {
            return;
        }

        suppressFullSaveUntil = System.currentTimeMillis() + POST_RECORD_SAVE_SUPPRESS_MS;
        CollabFilmClientNetwork.sendRecordingFinished(film.getId(), replayIndex, replay);
    }

    public static void finishSessionData(String filmId, int replayIndex, MapType replayData)
    {
        recordingSessionActive = false;

        if (!CollabFilmClientNetwork.isConnected() || filmId == null || filmId.isEmpty() || replayData == null)
        {
            return;
        }

        suppressFullSaveUntil = System.currentTimeMillis() + POST_RECORD_SAVE_SUPPRESS_MS;
        CollabFilmClientNetwork.sendRecordingFinishedData(filmId, replayIndex, replayData);
    }

    public static void cancelSession()
    {
        recordingSessionActive = false;
    }

    public static void stripTrailingCommands(Replay replay)
    {
        if (replay == null || replay.actions == null)
        {
            return;
        }

        List<Clip> all = replay.actions.get();

        if (all == null || all.isEmpty())
        {
            return;
        }

        int maxTick = 0;

        for (Clip clip : all)
        {
            maxTick = Math.max(maxTick, clip.tick.get() + clip.duration.get());
        }

        int trimThreshold = maxTick - 5;
        List<Clip> toRemove = new ArrayList<>();

        for (Clip clip : all)
        {
            Link type = BBSMod.getFactoryActionClips().getType(clip);

            if (clip.tick.get() >= trimThreshold && type != null && "command".equals(type.path))
            {
                toRemove.add(clip);
            }
        }

        for (Clip clip : toRemove)
        {
            replay.actions.remove(clip);
        }
    }

    public static void reset()
    {
        recordingSessionActive = false;
        suppressFullSaveUntil = 0L;
    }

    private CollabRecordingSync()
    {}
}
