package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.CapturedSpawnClips;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.collab.coop.CoopSessionClient;
import mchorse.bbs_mod.collab.film.CollabEditSyncQueue;
import mchorse.bbs_mod.collab.film.CollabFilmCache;
import mchorse.bbs_mod.collab.film.CollabFilmSnapshotClient;
import mchorse.bbs_mod.collab.film.CollabRecordingSync;
import mchorse.bbs_mod.collab.film.CollabUndoSync;
import mchorse.bbs_mod.collab.film.RemoteSyncGuard;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.dock.DockStackInfo;
import mchorse.bbs_mod.ui.film.utils.UIFilmUndoHandler;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;

import net.minecraft.client.MinecraftClient;

/**
 * Handles film document loading, default initialization, collab save/sync, undo/redo,
 * and recorded action/keyframe application for {@link UIFilmPanel}.
 */
final class FilmDocumentController
{
    private final UIFilmPanel panel;
    private boolean newFilm;
    private boolean showDetails = true;
    private boolean dirty;
    private boolean suppressDirty;

    FilmDocumentController(UIFilmPanel panel)
    {
        this.panel = panel;
    }

    boolean hasUnsavedChanges()
    {
        return this.panel.getData() != null && (this.dirty || CollabEditSyncQueue.hasDirtyEdits());
    }

    void markDirty()
    {
        if (!this.suppressDirty && !RemoteSyncGuard.isApplyingRemoteSync() && this.panel.getData() != null)
        {
            this.dirty = true;
        }
    }

    void markClean()
    {
        this.dirty = false;
    }

    void runWithoutDirty(Runnable action)
    {
        boolean prev = this.suppressDirty;

        this.suppressDirty = true;

        try
        {
            action.run();
        }
        finally
        {
            this.suppressDirty = prev;
        }
    }

    void fillDefaultData(Film data)
    {
        IdleClip clip = new IdleClip();
        Camera camera = new Camera();
        MinecraftClient mc = MinecraftClient.getInstance();

        camera.set(mc.player, MathUtils.toRad(mc.options.getFov().getValue()));

        clip.layer.set(8);
        clip.duration.set(BBSSettings.getDefaultDuration());
        clip.fromCamera(camera);
        data.camera.addClip(clip);

        data.stampCreationTimeNow();
        this.panel.presentation.initialize(data);

        this.newFilm = true;
        this.showDetails = true;
    }

    /** The next new film is filled without the window of its details, as no user asked for it. */
    void skipDetails()
    {
        this.showDetails = false;
    }

    void fillData(Film data, FilmLifecycleController lifecycle, FilmEditorUserActivity userActivity)
    {
        if (this.panel.getData() != null)
        {
            lifecycle.disableContext();
        }

        if (data != null)
        {
            this.panel.undoHandler = new UIFilmUndoHandler(this.panel);

            data.preCallback(this.panel.undoHandler::handlePreValues);
            data.postCallback((value, flags) ->
            {
                if (this.panel.getData() == data && !UIFilmUndoHandler.isWorkMetadata(value))
                {
                    this.markDirty();
                }
            });
            data.resolution.postCallback((value, flags) ->
            {
                if (this.panel.getData() == data)
                {
                    this.panel.applyPreviewSizeToBBS();
                }
            });
        }
        else
        {
            this.panel.undoHandler = null;
        }

        this.panel.duplicateFilm.setEnabled(data != null);

        this.panel.actionEditor.setClips(null);
        this.panel.runner.setWork(data == null ? null : data.camera);
        this.panel.cameraEditor.setClips(data == null ? null : data.camera);
        this.panel.replayEditor.setFilm(data);
        this.panel.cameraEditor.pickClip(null);

        this.panel.fillData();
        this.panel.controller.createEntities();

        if (this.newFilm)
        {
            Clip main = this.panel.getData().camera.get(0);
            boolean details = this.showDetails;

            this.panel.cameraEditor.clips.setSelected(main);
            this.panel.cameraEditor.pickClip(main);
            this.panel.getContext().defer(() ->
            {
                if (details && this.panel.getData() == data)
                {
                    this.panel.presentation.openProperties();
                }
            });
        }

        this.dirty = this.newFilm;
        this.newFilm = false;

        if (data != null)
        {
            userActivity.onFilmOpened();
        }
        else
        {
            userActivity.reset();
        }

        this.panel.updateTabVisibility();
    }

    boolean shouldSkipCloseSave(boolean closingPanel)
    {
        return closingPanel
            && CollabFilmClientNetwork.isConnected()
            && MinecraftClient.getInstance().getServer() == null
            && !CollabEditSyncQueue.hasDirtyEdits();
    }

    boolean shouldSuppressForceSave()
    {
        return CollabRecordingSync.shouldSuppressFullFilmSaveAfterRecording();
    }

    void beforeForceSave()
    {
        CollabEditSyncQueue.flush(this.panel);
        this.panel.presentation.initialize(this.panel.getData());
    }

    void afterForceSave()
    {
        this.markClean();
        this.panel.presentation.saved();

        Film data = this.panel.getData();

        if (data != null && CollabFilmClientNetwork.isConnected())
        {
            String filmId = data.getId();

            CollabFilmSnapshotClient.consumeCloseSaveBroadcastSuppressed(filmId);

            if (!CollabFilmCache.isCachedFilmLoad(filmId))
            {
                CollabEditSyncQueue.markCommitted();
            }
        }
    }

    void receiveActions(String filmId, int replayId, int tick, BaseType clips)
    {
        Film film = this.panel.getData();

        if (film != null && film.getId().equals(filmId) && CollectionUtils.inRange(film.replays.getList(), replayId))
        {
            Replay target = film.replays.getList().get(replayId);
            Runnable edit = () -> BaseValue.edit(target, IValueListener.FLAG_UNMERGEABLE, (replay) ->
            {
                Clips newClips = new Clips("", BBSMod.getFactoryActionClips());

                newClips.fromData(clips);
                CapturedSpawnClips.leaveOut(newClips, film);
                replay.actions.copyOver(newClips, tick);
            });

            /* The actions of a take come back after it ended: they are part of its step of the history */
            if (this.panel.undoHandler == null || !this.panel.undoHandler.foldIntoTake(film, target, edit))
            {
                edit.run();
            }
        }

        /* The server merged the replay of the recording (sent when it stopped, with no actions yet) into its copy of the film: the replay goes again, now with them, so the copy that the
         * server plays and saves has them too */
        if (film != null && film.getId().equals(filmId) && CollectionUtils.inRange(film.replays.getList(), replayId) && !CoopSessionClient.isInSession())
        {
            CollabRecordingSync.finishSessionData(filmId, replayId, film.replays.getList().get(replayId).toData().asMap());
        }

        /* A recording is sent to the server before its actions come back, so the save that follows them cannot wait for the end of the hold on full saves of CollabRecordingSync: without
         * it the server plays a film with no actions in it. In a co-op take the saves stay held back, as the peers' edits are merged there */
        if (CollabRecordingSync.shouldSuppressFullFilmSaveAfterRecording() && !CoopSessionClient.isInSession())
        {
            this.panel.forceSaveNow();

            return;
        }

        this.panel.save();
    }

    void applyRecordedKeyframes(Recorder recorder, Film film)
    {
        if (film == null || (CoopSessionClient.isInSession() && (CoopSessionClient.room == null || !film.getId().equals(CoopSessionClient.room.filmId))))
        {
            if (CoopSessionClient.isCoopTakeActive())
            {
                CoopSessionClient.sendTakeDirect(recorder);
            }

            return;
        }

        FilmRecordingMerge.applyRecordedKeyframes(recorder, film);
        this.panel.showRecordedReplays();

        Replay replay = recorder == null ? null : recorder.resolveTarget(film);

        if (replay != null)
        {
            CollabRecordingSync.finishSession(film, replay, recorder.getMobCapture().takeFinishedReplays());
        }
        else if (recorder != null && recorder.isPovClipTake())
        {
            CollabRecordingSync.cancelSession();
        }
    }

    void undo()
    {
        if (!BbsOpClientState.canEditPanel(this.panel))
        {
            return;
        }

        Film data = this.panel.getData();

        if (data != null && data.getEditBinding() != null)
        {
            data.getEditBinding().requestUndo();

            return;
        }

        if (data != null && this.panel.undoHandler.getUndoManager().undo(data))
        {
            UIUtils.playClick();
            CollabUndoSync.broadcast(this.panel, false);
        }
    }

    void redo()
    {
        if (!BbsOpClientState.canEditPanel(this.panel))
        {
            return;
        }

        Film data = this.panel.getData();

        if (data != null && data.getEditBinding() != null)
        {
            data.getEditBinding().requestRedo();

            return;
        }

        if (data != null && this.panel.undoHandler.getUndoManager().redo(data))
        {
            UIUtils.playClick();
            CollabUndoSync.broadcast(this.panel, true);
        }
    }

    /** The tabs of the film where a change is made, the ones that an undo can bring forward (the most specific first: the others can be in front at the same time in a split layout) */
    private static final String[] CHANGE_TABS = {
        UIFilmPanel.PANEL_VARIABLES_ID, UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID, UIFilmPanel.PANEL_POV_TIMELINE_ID, "actionTimeline", "replayTimeline", "main"
    };

    void applyUndoData(MapType data)
    {
        this.focusChangeTab(data.getString("timeline_tab"));

        this.panel.setCursor(data.getInt("tick"));
        this.panel.controller.createEntities();
    }

    /**
     * Brings forward the tab where a change was made, when the setting asks for it: only when that tab is not the one in use already and can be shown (a tab that the layout hides, or
     * that does not exist any more, leaves the one in use in front).
     */
    private void focusChangeTab(String tab)
    {
        if (tab == null || tab.isEmpty() || !BBSSettings.editorUndoFocusesTab.get() || this.panel.dock.isDockPanelActive(tab))
        {
            return;
        }

        DockStackInfo stack = this.panel.dock.getDockStackByPanelId().get(tab);

        if (stack == null)
        {
            return;
        }

        this.panel.editorModes.focusPanel(tab);
        this.panel.dock.activateDockStackTab(stack.getAnchorPanelId(), tab);
    }

    void collectUndoData(MapType data)
    {
        data.putInt("tick", this.panel.getCursor());

        /* The tab that is in front where the change is made: the editor in use if it is one of them, the first of the others otherwise */
        String selected = this.panel.editorModes.selectedTabId();

        if (selected != null && this.panel.dock.isDockPanelActive(selected))
        {
            data.putString("timeline_tab", selected);

            return;
        }

        for (String tab : CHANGE_TABS)
        {
            if (this.panel.dock.isDockPanelActive(tab))
            {
                data.putString("timeline_tab", tab);

                return;
            }
        }
    }
}
