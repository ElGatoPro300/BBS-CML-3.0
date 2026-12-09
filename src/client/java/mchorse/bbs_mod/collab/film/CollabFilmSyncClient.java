package mchorse.bbs_mod.collab.film;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.collab.coop.CoopSessionClient;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.collab.presence.CollabPresenceClient;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIClips;
import mchorse.bbs_mod.ui.film.UIClipsPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeDopeSheet;
import mchorse.bbs_mod.utils.clips.Clip;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

import net.minecraft.client.MinecraftClient;
import net.minecraft.network.PacketByteBuf;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Applies incoming authoritative film saves, incremental path deltas, replay swaps,
 * undo rejections, and repository change notifications onto the open client editor
 * while preserving user selections and orbit camera state.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CollabFilmSyncClient
{
    private static final Logger LOGGER = LoggerFactory.getLogger(CollabFilmSyncClient.class);

    private static final Set<String> SERVER_KEPT_KEYS = Set.of("time_spent_active", "contributors");

    public static void handleFilmBranchLabel(String filmId, String branch)
    {
        if (filmId == null || filmId.isEmpty() || branch == null || branch.isEmpty())
        {
            return;
        }

        CollabFilmCache.setFilmBranch(filmId, branch);
    }

    public static void handleFilmBranchState(String filmId, String branch, BaseType data)
    {
        if (filmId == null || filmId.isEmpty() || data == null || !data.isMap())
        {
            return;
        }

        CollabFilmCache.clearPendingCheckout(filmId);

        if (branch != null && !branch.isEmpty())
        {
            CollabFilmCache.setFilmBranch(filmId, branch);
        }

        String effectiveBranch = branch != null && !branch.isEmpty() ? branch : CollabFilmCache.getFilmBranch(filmId);
        MapType cached = CollabFilmCache.getCachedFilmData(filmId, effectiveBranch);
        boolean unchanged = cached != null && cached.equals(data);

        CollabFilmCache.putCachedFilmData(filmId, effectiveBranch, data);

        if (!unchanged)
        {
            applyFullFilmPacket(filmId, data, true);
        }
    }

    public static void handleFilmSavedSync(String filmId, String branch, BaseType data)
    {
        if (filmId == null || filmId.isEmpty() || data == null || !data.isMap())
        {
            return;
        }

        /* Right after a recording the server answers the replay it was sent (it has no actions yet) with the film it merged it into: applying it would take the actions that the editor just
         * received out of the film, and the save that follows would write the film without them. What the server holds is sent again with them, see FilmDocumentController#receiveActions */
        if (CollabRecordingSync.shouldSuppressFullFilmSaveAfterRecording() && !CoopSessionClient.isInSession())
        {
            LOGGER.info("Film sync: the saved film of the server was ignored, a take just ended ({} replays)", data.asMap().getList("replays").size());

            return;
        }

        LOGGER.info("Film sync: the server sent the saved film {} with {} replays", filmId, data.asMap().getList("replays").size());

        String pending = CollabFilmCache.pendingCheckoutBranch(filmId);
        String previousBranch = CollabFilmCache.getFilmBranch(filmId);

        if (branch != null && !branch.isEmpty())
        {
            if (!previousBranch.isEmpty() && !branch.equals(previousBranch) && !branch.equals(pending))
            {
                return;
            }

            if (pending != null && branch.equals(pending))
            {
                CollabFilmCache.clearPendingCheckout(filmId);
            }
        }
        else if (pending != null)
        {
            return;
        }

        boolean branchChanged = branch != null && !branch.isEmpty()
            && (previousBranch.isEmpty() || !previousBranch.equals(branch));

        if (branch != null && !branch.isEmpty())
        {
            CollabFilmCache.setFilmBranch(filmId, branch);
        }

        String effectiveBranch = branch != null && !branch.isEmpty() ? branch : CollabFilmCache.getFilmBranch(filmId);

        CollabFilmCache.putCachedFilmData(filmId, effectiveBranch, data);
        applyFullFilmPacket(filmId, data, branchChanged);
    }

    /** Whether two serialized films are the same apart from the keys that the server keeps (time spent and contributors) */
    private static boolean isSameFilmContent(MapType incoming, MapType local)
    {
        for (String key : incoming.keys())
        {
            if (!SERVER_KEPT_KEYS.contains(key) && !Objects.equals(incoming.get(key), local.get(key)))
            {
                return false;
            }
        }

        for (String key : local.keys())
        {
            if (!SERVER_KEPT_KEYS.contains(key) && !incoming.has(key))
            {
                return false;
            }
        }

        return true;
    }

    private static void applyFullFilmPacket(String filmId, BaseType data, boolean force)
    {
        /* A take of this film is running: the film in memory is the one the recorder writes the replays and the captured mobs into, and the server only has the film as it was when the take began.
         * Replacing it now would throw the replays of the take away (and the mobs the recorder follows with them); the finished take is sent to the server when it ends */
        Recorder recording = BBSModClient.getFilms().getRecorder();

        if (recording != null && recording.film.getId() != null && recording.film.getId().equals(filmId) && !CoopSessionClient.isInSession())
        {
            LOGGER.info("Film sync: the film of the server was ignored while a take of it is running");

            return;
        }

        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIFilmPanel panel = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);
        boolean openVisible = panel != null && panel.getData() != null && filmId.equals(panel.getData().getId()) && panel.isVisible();

        if (openVisible)
        {
            /* What came is what the open film already is (the answer of the server when a film is entered, for one), apart from the bookkeeping that only the server keeps: applying it would replace the
             * replays of the film with copies and announce a save that did not happen */
            if (isSameFilmContent(data.asMap(), panel.getData().toData().asMap()))
            {
                return;
            }

            applyFullFilmUpdate(panel, data.asMap(), force);
            notifyFilmSyncApplied(panel, filmId);
            CollabEditSyncQueue.markChanged();
            CollabEditSyncQueue.markCommitted();

            return;
        }

        if (panel != null && panel.getData() != null && filmId.equals(panel.getData().getId()))
        {
            applyHiddenFilmUpdate(panel, data.asMap());
        }

        saveReceivedFilm(filmId, data.asMap());
        CollabEditSyncQueue.markChanged();
        CollabEditSyncQueue.markCommitted();
    }

    public static void handleFilmDataSync(String filmId, String branch, List<String> path, BaseType data)
    {
        if (filmId == null || filmId.isEmpty() || path == null || data == null)
        {
            return;
        }

        String knownBranch = CollabFilmCache.getFilmBranch(filmId);

        if (!knownBranch.isEmpty() && branch != null && !branch.isEmpty() && !knownBranch.equals(branch))
        {
            return;
        }

        applyIncomingFilmDataSync(filmId, path, data);
    }

    public static void handleUndoRejected(byte[] payload)
    {
        if (payload == null)
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeBytes(payload);

        String filmId = buf.readString();
        int count = Math.max(0, Math.min(buf.readInt(), 256));
        List<List<String>> paths = new ArrayList<>(count);
        List<BaseType> datas = new ArrayList<>(count);

        for (int i = 0; i < count; i++)
        {
            int pathSize = Math.max(0, Math.min(buf.readInt(), 64));
            List<String> path = new ArrayList<>(pathSize);

            for (int j = 0; j < pathSize; j++)
            {
                path.add(buf.readString());
            }

            int len = Math.max(0, buf.readInt());
            byte[] bytes = new byte[len];

            buf.readBytes(bytes);

            BaseType parsed = DataStorageUtils.readFromBytes(bytes);

            if (parsed != null)
            {
                paths.add(path);
                datas.add(parsed);
            }
        }

        MinecraftClient.getInstance().execute(() ->
        {
            for (int i = 0; i < paths.size(); i++)
            {
                applyIncomingFilmDataSync(filmId, paths.get(i), datas.get(i));
            }

            UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
            UIFilmPanel panel = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);

            if (panel != null && panel.getContext() != null)
            {
                panel.getContext().notifyError(UIKeys.COLLAB_UNDO_REJECTED);
            }
        });
    }

    public static void handleFilmDeleted(String filmId)
    {
        if (filmId == null || filmId.isEmpty())
        {
            return;
        }

        try
        {
            BBSMod.getFilms().delete(filmId);
        }
        catch (Exception ignored)
        {}

        CollabFilmCache.evict(filmId);

        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIFilmPanel panel = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);

        if (panel != null)
        {
            if (panel.getData() != null && filmId.equals(panel.getData().getId()))
            {
                panel.fill(null);
            }

            panel.requestNames();
        }
    }

    public static void handleFilmRenamed(String oldId, String newId)
    {
        if (oldId == null || newId == null || oldId.isEmpty() || newId.isEmpty())
        {
            return;
        }

        try
        {
            BBSMod.getFilms().rename(oldId, newId);
        }
        catch (Exception ignored)
        {}

        CollabFilmCache.rename(oldId, newId);

        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIFilmPanel panel = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);

        if (panel != null)
        {
            panel.onDataRenamed(oldId, newId);

            if (panel.getData() != null && oldId.equals(panel.getData().getId()))
            {
                panel.getData().setId(newId);
            }

            panel.requestNames();
        }
    }

    public static void handleFilmListChanged()
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIFilmPanel panel = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);

        if (panel != null)
        {
            panel.requestNames();
        }
    }

    public static void applyReplaySwap(String filmId, int from, int to)
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIFilmPanel panel = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);

        if (panel == null || panel.getData() == null || !filmId.equals(panel.getData().getId()))
        {
            return;
        }

        List<Replay> list = panel.getData().replays.getList();

        if (from < 0 || to < 0 || from >= list.size() || to >= list.size() || from == to)
        {
            return;
        }

        Replay currentReplay = panel.replayEditor == null ? null : panel.replayEditor.getReplay();

        try (RemoteSyncGuard.Scope ignored = RemoteSyncGuard.enter())
        {
            Replay moving = list.remove(from);

            list.add(to, moving);
            panel.fillData();

            if (panel.replayEditor != null && panel.replayEditor.replaysList != null && panel.replayEditor.replaysList.replays != null)
            {
                panel.replayEditor.replaysList.replays.refreshReplayList();
                panel.replayEditor.replaysList.replays.update();

                if (currentReplay != null)
                {
                    panel.replayEditor.setReplay(currentReplay, true, true);
                }
            }

            panel.getController().createEntities();
        }
    }

    private static void applyFullFilmUpdate(UIFilmPanel panel, MapType data, boolean force)
    {
        Film film = panel.getData();

        LOGGER.info("Film sync: the open film is replaced by the one of the server, {} replays become {} (recording session active: {})", film.replays.getList().size(), data.getList("replays").size(), CollabRecordingSync.isRecordingSessionActive());

        if (!force && FilmPathResolver.wouldClearLocalCamera(film, data))
        {
            return;
        }

        Film incoming = new Film();

        incoming.fromData(data);

        if (!force && FilmPathResolver.clipCount(film.camera) > 0 && FilmPathResolver.clipCount(incoming.camera) == 0)
        {
            return;
        }

        List<Integer> cameraSel = copyClipSelection(panel.cameraEditor);
        List<Integer> actionSel = copyClipSelection(panel.actionEditor);
        Map<String, List<Integer>> keyframeSel = copyKeyframeSelection(panel);
        Replay currentReplay = panel.replayEditor == null ? null : panel.replayEditor.getReplay();
        int currentIdx = CollabPresenceClient.getCurrentReplayIndex(panel, film);
        List<Replay> previousReplays = new ArrayList<>(film.replays.getList());
        int matchedIdx = currentReplay == null ? -1 : ReplayStructureHelper.findMatchingReplayIndex(currentReplay, incoming.replays.getList(), film.replays.getList().indexOf(currentReplay));

        if (matchedIdx < 0 && !incoming.replays.getList().isEmpty() && currentIdx >= 0)
        {
            matchedIdx = Math.min(currentIdx, incoming.replays.getList().size() - 1);
        }

        try (RemoteSyncGuard.Scope ignored = RemoteSyncGuard.enter())
        {
            film.fromData(incoming.toData());

            if (!hasEmbeddedCameraKeyframeEditor(panel))
            {
                panel.fillData();
            }

            if (panel.replayEditor != null && panel.replayEditor.replaysList != null && panel.replayEditor.replaysList.replays != null)
            {
                panel.replayEditor.replaysList.replays.refreshReplayList();
                panel.replayEditor.replaysList.replays.update();
            }

            panel.getController().createEntities();
            restoreReplaySelection(panel, film.replays.getList(), matchedIdx);
        }

        restoreClipSelection(panel.cameraEditor, cameraSel);
        restoreClipSelection(panel.actionEditor, actionSel);
        restoreKeyframeSelection(panel, keyframeSel);

        if (panel.replayEditor != null && panel.replayEditor.keyframeEditor != null && panel.replayEditor.keyframeEditor.view != null)
        {
            panel.replayEditor.keyframeEditor.view.getGraph().pickSelected();
        }

        int refreshedIdx = CollabPresenceClient.getCurrentReplayIndex(panel, film);

        CollabPresenceClient.setLocalReplaySelection(film.getId(), refreshedIdx);
        CollabFilmClientNetwork.sendReplaySelection(film.getId(), refreshedIdx);
        CollabFilmSnapshotClient.reannounceReplaySelection(panel, film.getId());
    }

    private static void applyHiddenFilmUpdate(UIFilmPanel panel, MapType data)
    {
        Film film = panel.getData();

        LOGGER.info("Film sync: the hidden film is replaced by the one of the server, {} replays become {} (recording session active: {})", film.replays.getList().size(), data.getList("replays").size(), CollabRecordingSync.isRecordingSessionActive());
        Replay currentReplay = panel.replayEditor == null ? null : panel.replayEditor.getReplay();
        Film incoming = new Film();

        incoming.fromData(data);

        int matchedIdx = currentReplay == null ? -1 : ReplayStructureHelper.findMatchingReplayIndex(currentReplay, incoming.replays.getList(), film.replays.getList().indexOf(currentReplay));

        try (RemoteSyncGuard.Scope ignored = RemoteSyncGuard.enter())
        {
            film.fromData(incoming.toData());

            if (panel.replayEditor != null && matchedIdx >= 0 && matchedIdx < film.replays.getList().size())
            {
                panel.replayEditor.setReplay(film.replays.getList().get(matchedIdx), false, false);
            }

            panel.getController().createEntities();
        }
    }

    private static void applyIncomingFilmDataSync(String filmId, List<String> path, BaseType data)
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIFilmPanel panel = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);

        if (panel == null || panel.getData() == null || !filmId.equals(panel.getData().getId()))
        {
            return;
        }

        Film film = panel.getData();

        if (FilmPathResolver.wouldClearLocalCamera(film, path, data))
        {
            return;
        }

        int currentIdx = CollabPresenceClient.getCurrentReplayIndex(panel, film);
        Replay previousReplay = panel.replayEditor == null ? null : panel.replayEditor.getReplay();
        boolean structureSync = isReplayStructurePath(path);
        boolean applied;

        try (RemoteSyncGuard.Scope ignored = RemoteSyncGuard.enter())
        {
            applied = FilmPathResolver.applyAtPath(film, path, data, null);
        }

        if (!applied)
        {
            return;
        }

        CollabEditSyncQueue.markChanged();

        if (structureSync)
        {
            restoreReplayAfterStructureSync(panel, previousReplay, currentIdx);

            return;
        }

        if (isKeyframeOnlySyncPath(path))
        {
            refreshEmbeddedClipKeyframeEditor(panel);

            return;
        }

        panel.fillData();

        if (panel.replayEditor != null && panel.replayEditor.replaysList != null && panel.replayEditor.replaysList.replays != null)
        {
            panel.replayEditor.replaysList.replays.update();
        }

        panel.getController().createEntities();

        Replay currentReplay = panel.replayEditor == null ? null : panel.replayEditor.getReplay();

        if (isCurrentReplayPath(film, path, currentReplay) && shouldUpdateChannels(path) && panel.replayEditor != null)
        {
            panel.replayEditor.updateChannelsList();

            if (panel.povEditor != null)
            {
                panel.povEditor.updateChannelsList();
            }
        }

        if (isReplayPath(path) && currentReplay != null && panel.replayEditor != null)
        {
            panel.replayEditor.setReplay(currentReplay, false, false);
        }

        int newIdx = CollabPresenceClient.getCurrentReplayIndex(panel, film);

        CollabFilmClientNetwork.sendReplaySelection(film.getId(), newIdx);
    }

    private static void restoreReplayAfterStructureSync(UIFilmPanel panel, Replay previousReplay, int previousIdx)
    {
        Film film = panel.getData();

        if (film == null || panel.replayEditor == null)
        {
            return;
        }

        List<Replay> replays = film.replays.getList();
        int remappedIdx = previousReplay == null ? -1 : ReplayStructureHelper.findMatchingReplayIndex(previousReplay, replays, previousIdx);

        if (remappedIdx < 0 && !replays.isEmpty() && previousIdx >= 0)
        {
            remappedIdx = Math.min(previousIdx, replays.size() - 1);
        }

        panel.fillData();

        if (panel.replayEditor.replaysList != null && panel.replayEditor.replaysList.replays != null)
        {
            panel.replayEditor.replaysList.replays.refreshReplayList();
            panel.replayEditor.replaysList.replays.update();
        }

        panel.getController().createEntities();
        restoreReplaySelection(panel, replays, remappedIdx);

        int confirmed = CollabPresenceClient.getCurrentReplayIndex(panel, film);

        CollabPresenceClient.setLocalReplaySelection(film.getId(), confirmed);
        CollabFilmClientNetwork.sendReplaySelection(film.getId(), confirmed);
        CollabFilmSnapshotClient.reannounceReplaySelection(panel, film.getId());
    }

    private static void restoreReplaySelection(UIFilmPanel panel, List<Replay> replays, int index)
    {
        if (panel.replayEditor == null)
        {
            return;
        }

        if (replays.isEmpty())
        {
            panel.replayEditor.setReplay(null, false, false);

            return;
        }

        int clamped = index < 0 ? 0 : Math.min(index, replays.size() - 1);
        Replay target = replays.get(clamped);

        panel.replayEditor.setReplay(target, true, false);
    }

    public static void saveReceivedFilm(String filmId, MapType data)
    {
        try
        {
            BBSMod.getFilms().save(filmId, data);
            ContentType.FILMS.getRepository().save(filmId, data);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private static void notifyFilmSyncApplied(UIFilmPanel panel, String filmId)
    {
        UIContext context = panel.getContext();

        if (context != null)
        {
            context.notifySuccess(UIKeys.PANELS_SAVED_NOTIFICATION.format(filmId));
        }
    }

    private static boolean hasEmbeddedCameraKeyframeEditor(UIFilmPanel panel)
    {
        if (panel == null || panel.cameraEditor == null || panel.cameraEditor.clips == null)
        {
            return false;
        }

        UIElement embedded = panel.cameraEditor.clips.getEmbeddedView();

        return embedded instanceof UIKeyframeEditor && embedded.isVisible();
    }

    private static void refreshEmbeddedClipKeyframeEditor(UIFilmPanel panel)
    {
        if (panel == null || panel.cameraEditor == null || panel.cameraEditor.clips == null)
        {
            return;
        }

        UIElement embedded = panel.cameraEditor.clips.getEmbeddedView();

        if (embedded instanceof UIKeyframeEditor editor && editor.view != null)
        {
            editor.view.getGraph().pickSelected();
        }
    }

    private static boolean isReplayPath(List<String> path)
    {
        int idx = path.indexOf("replays");

        return idx >= 0 && path.size() > idx + 1;
    }

    private static boolean isReplayStructurePath(List<String> path)
    {
        int idx = path.indexOf("replays");

        return idx >= 0 && path.size() <= idx + 2;
    }

    private static boolean isKeyframeOnlySyncPath(List<String> path)
    {
        int sectionIdx = FilmPathResolver.syncSectionIndex(path);

        if (sectionIdx < 0)
        {
            return false;
        }

        String section = path.get(sectionIdx);

        if ("replays".equals(section))
        {
            int rel = path.size() - sectionIdx;

            return rel >= 4 || (rel == 3 && "keyframes".equals(path.get(sectionIdx + 2)));
        }

        return FilmPathResolver.isClipKeyframeOnlyPath(path);
    }

    private static boolean isCurrentReplayPath(Film film, List<String> path, Replay current)
    {
        if (!isReplayPath(path) || current == null || film == null)
        {
            return false;
        }

        int currentIdx = film.replays.getList().indexOf(current);
        int replaysIdx = path.indexOf("replays");

        return currentIdx >= 0 && replaysIdx >= 0 && path.size() > replaysIdx + 1
            && String.valueOf(currentIdx).equals(path.get(replaysIdx + 1));
    }

    private static boolean shouldUpdateChannels(List<String> path)
    {
        if (path.size() == 3)
        {
            return true;
        }

        if (path.size() != 4)
        {
            return false;
        }

        String segment = path.get(3);

        return "form".equals(segment) || "properties".equals(segment);
    }

    private static List<Integer> copyClipSelection(UIClipsPanel clipsPanel)
    {
        if (clipsPanel == null || clipsPanel.clips == null)
        {
            return Collections.emptyList();
        }

        return new ArrayList<>(clipsPanel.clips.getSelection());
    }

    private static void restoreClipSelection(UIClipsPanel clipsPanel, List<Integer> selection)
    {
        if (clipsPanel == null || clipsPanel.clips == null || selection == null || selection.isEmpty())
        {
            return;
        }

        UIClips clips = clipsPanel.clips;

        clips.setSelection(selection);

        List<Clip> list = clips.getClips() == null ? Collections.emptyList() : clips.getClips().get();
        int first = selection.get(0);

        if (first >= 0 && first < list.size())
        {
            clips.pickClip(list.get(first));
        }
    }

    private static Map<String, List<Integer>> copyKeyframeSelection(UIFilmPanel panel)
    {
        Map<String, List<Integer>> saved = new HashMap<>();

        if (panel.replayEditor == null || panel.replayEditor.keyframeEditor == null || panel.replayEditor.keyframeEditor.view == null)
        {
            return saved;
        }

        if (panel.replayEditor.keyframeEditor.view.getGraph() instanceof UIKeyframeDopeSheet dopeSheet)
        {
            for (UIKeyframeSheet sheet : dopeSheet.getSheets())
            {
                if (sheet.selection != null && !sheet.selection.getIndices().isEmpty())
                {
                    saved.put(sheet.id, new ArrayList<>(sheet.selection.getIndices()));
                }
            }
        }

        return saved;
    }

    private static void restoreKeyframeSelection(UIFilmPanel panel, Map<String, List<Integer>> saved)
    {
        if (saved == null || saved.isEmpty() || panel.replayEditor == null || panel.replayEditor.keyframeEditor == null || panel.replayEditor.keyframeEditor.view == null)
        {
            return;
        }

        if (panel.replayEditor.keyframeEditor.view.getGraph() instanceof UIKeyframeDopeSheet dopeSheet)
        {
            for (UIKeyframeSheet sheet : dopeSheet.getSheets())
            {
                List<Integer> indices = saved.get(sheet.id);

                if (indices != null && sheet.selection != null)
                {
                    for (Integer idx : indices)
                    {
                        sheet.selection.add(idx);
                    }
                }
            }
        }
    }

    private CollabFilmSyncClient()
    {}
}
