package mchorse.bbs_mod.collab.film;

import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;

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

    private static MapType povBaseline = new MapType();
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
        povBaseline = film == null ? new MapType() : CollabPovMerge.filmBaseline(film.toData().asMap());

        if (CollabFilmClientNetwork.isConnected() && film != null && film.getId() != null && !film.getId().isEmpty())
        {
            CollabFilmClientNetwork.sendRecordingBaselineSnapshot(film.getId(), film);
        }
    }

    public static void finishSession(Film film, Replay replay)
    {
        finishSession(film, replay, List.of());
    }

    /**
     * @param captured the replays of the mobs that the take captured: the server has them only as they were when they were captured, so it gets them whole with the take
     */
    public static void finishSession(Film film, Replay replay, List<Replay> captured)
    {
        MapType baseline = povBaseline;
        povBaseline = new MapType();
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
        replay.ensureUid();

        MapType payload = replay.toData().asMap();
        payload.put(CollabPovMerge.BASE_KEY, baseline.get(String.valueOf(replayIndex)));
        payload.put(RecordingMobs.KEY, RecordingMobs.pack(film, replay, captured));
        CollabFilmClientNetwork.sendRecordingFinishedData(film.getId(), replayIndex, payload);
    }

    public static void finishSessionData(String filmId, int replayIndex, MapType replayData)
    {
        povBaseline = new MapType();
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
        povBaseline = new MapType();
        recordingSessionActive = false;
    }

    public static void reset()
    {
        povBaseline = new MapType();
        recordingSessionActive = false;
        suppressFullSaveUntil = 0L;
    }

    private CollabRecordingSync()
    {}
}
