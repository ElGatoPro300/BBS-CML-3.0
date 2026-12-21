package mchorse.bbs_mod.ui.film.utils;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.ActionState;
import mchorse.bbs_mod.collab.film.CollabEditSyncQueue;
import mchorse.bbs_mod.collab.film.FilmPathResolver;
import mchorse.bbs_mod.collab.film.RemoteSyncGuard;
import mchorse.bbs_mod.collab.film.ReplayStructureHelper;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.Replays;
import mchorse.bbs_mod.forms.forms.ParticleGroupForm;
import mchorse.bbs_mod.forms.forms.particlegroup.ValueParticleEmitters;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueForm;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.utils.undo.ValueChangeUndo;
import mchorse.bbs_mod.ui.forms.editors.UIFormUndoHandler;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.Timer;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.undo.CompoundUndo;
import mchorse.bbs_mod.utils.undo.IUndo;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public class UIFilmUndoHandler extends UIFormUndoHandler
{
    private Timer actionsTimer = new Timer(100);
    private Set<BaseValue> syncData = new HashSet<>();
    private final Set<DataPath> undoPaths = new LinkedHashSet<>();
    /** An undo or a redo took actions out of the film or put them back: the server plays it again from its start, with the film it was just given, so the world goes back to what it was */
    private boolean restartPlayback;
    /** The film as it was when a take began, while one is running: the whole take becomes one undo step instead of one for every tick it writes. */
    private BaseType takeBefore;
    /** The step of the history that the last take made, while it is the last one: what the server sends back for the take joins it. */
    private ValueChangeUndo lastTake;
    /** Whether an edit that belongs to the last take is being made: it is not a step of its own. */
    private boolean foldingIntoTake;

    public UIFilmUndoHandler(UIFilmPanel panel)
    {
        super(panel);
    }

    /** @return whether a take is running, so another change that wants to be one step cannot use the take */
    public boolean isTaking()
    {
        return this.takeBefore != null;
    }

    /**
     * A take is starting: the changes it makes (the replays of the captured mobs, the keyframes of every tick) are
     * not undo steps of their own, because hundreds of them would push the replays out of the history.
     */
    public void beginTake(Film film)
    {
        if (this.takeBefore == null && film != null)
        {
            this.submitUndo();
            this.takeBefore = film.replays.toData();
        }
    }

    /**
     * The take is over: what it did to the film is one step of the history, so one undo takes the whole take (and the
     * mobs it captured) away and one redo brings it back. The merge of the take into its replay that follows joins it.
     */
    public void endTake(Film film)
    {
        BaseType before = this.takeBefore;

        this.takeBefore = null;
        this.cachedValues.clear();

        if (before == null || film == null)
        {
            return;
        }

        /* The replays are what a take changes in the film, and what the server follows and checks an undo against */
        BaseType after = film.replays.toData();

        if (Objects.equals(before, after))
        {
            return;
        }

        ValueChangeUndo undo = new ValueChangeUndo(film.replays.getPath(), before, after);

        undo.uiBefore = new MapType();
        undo.uiAfter = new MapType();
        /* A step of its own: one undo takes this take and not the one before it, or a change of the replays that comes next */
        undo.noMerging();

        this.undoManager.pushUndo(undo);
        this.lastTake = undo;
    }

    /**
     * Makes an edit that is part of the take that just ended, and not an edit of the user: the server answers a take with the actions it
     * recorded some time after the take is over. Those are part of the same step of the history, or one undo would leave them behind
     * and the redo would not bring them back.
     *
     * @return false when the last take is not the last step any more (something else was done, or it was undone); the edit is not made then
     */
    public boolean foldIntoTake(Film film, BaseValue edited, Runnable edit)
    {
        if (this.lastTake == null || film == null || this.takeBefore != null || this.undoManager.getCurrentUndo() != this.lastTake)
        {
            return false;
        }

        this.foldingIntoTake = true;

        try
        {
            edit.run();
        }
        finally
        {
            this.foldingIntoTake = false;
        }

        this.lastTake.newValue = film.replays.toData();
        this.handleValue(edited);

        return true;
    }

    @Override
    public void handlePreValues(BaseValue baseValue, int flag)
    {
        /* time_spent_active is a passive counter updated every second; it should not
         * pollute undo history with dozens of entries per minute */
        if (this.takeBefore != null || this.foldingIntoTake || RemoteSyncGuard.isApplyingRemoteSync() || isWorkMetadata(baseValue))
        {
            return;
        }

        super.handlePreValues(baseValue, flag);
    }

    @Override
    protected void undoApplied(IUndo<ValueGroup> undo, boolean redo)
    {
        UIFilmPanel panel = (UIFilmPanel) this.uiElement;

        if (RemoteSyncGuard.isApplyingRemoteSync() || panel.getData() == null)
        {
            return;
        }

        panel.markUnsavedChanges();

        List<IUndo<ValueGroup>> changes = undo instanceof CompoundUndo<ValueGroup> compound ? compound.getUndos() : List.of(undo);
        boolean emitters = false;

        for (IUndo<ValueGroup> change : changes)
        {
            if (change instanceof ValueChangeUndo valueChange)
            {
                BaseValue value = FilmPathResolver.resolveValue(panel.getData(), valueChange.getName());

                /* The emitters of a Particle group were put back as other objects: the tracks the timeline lists are of the ones that were there */
                emitters |= value instanceof ValueParticleEmitters || value instanceof ParticleGroupForm || value instanceof ValueForm;

                if (value != null && value == panel.getData().replays)
                {
                    /* The replays of the film changed under the editor (a take was undone or redone): the list and the entities are made again, and the
                     * replay that the editor shows is another object now, so it is picked again or its timelines would keep showing the keyframes it had */
                    Replay shown = panel.replayEditor.getReplay();

                    panel.replayEditor.replaysList.replays.refreshReplayList();
                    this.reselectReplay(panel, shown);
                    panel.getController().createEntities();
                }

                /* The server that plays the film gets the value that the undo or the redo left, as after an edit. The collaborators do not go
                 * this way: CollabUndoSync sends them the undo itself, and a value queued here would make it send a rollback of its own */
                if (value != null && !isWorkMetadata(value) && this.isReplayActions(value))
                {
                    /* The path, not the value: another undo before the timer runs can replace the objects, and the clips are known by their index.
                     * What the path holds is looked up again when it is sent */
                    this.undoPaths.add(valueChange.getName().copy());
                    this.actionsTimer.mark();
                }
                else if (value instanceof Film && !isWorkMetadata(value))
                {
                    /* A change of the whole film (a recording is applied as one: its keyframes and its actions at once) is none of the paths above, so the server kept playing the actions that the
                     * undo took out of the film */
                    this.undoPaths.add(new DataPath("replays"));
                    this.actionsTimer.mark();
                }

                if (value != null && this.touchesActions(value))
                {
                    this.restartPlayback = true;
                    this.actionsTimer.mark();
                }
            }
        }

        if (emitters)
        {
            /* The tracks are listed again, and the entities that play are made again from the forms that the undo left */
            panel.replayEditor.updateChannelsList();
            panel.getController().createEntities();
        }
    }

    /** Shows again the replay that the editor had, as the object that the film has now, or the one at its position when the take took it away. */
    private void reselectReplay(UIFilmPanel panel, Replay shown)
    {
        List<Replay> replays = panel.getData().replays.getList();
        int index = -1;

        if (shown != null && !shown.uid.get().isEmpty())
        {
            for (int i = 0; i < replays.size(); i++)
            {
                if (shown.uid.get().equals(replays.get(i).uid.get()))
                {
                    index = i;

                    break;
                }
            }
        }

        if (shown != null && index < 0)
        {
            int hint = -1;

            try
            {
                hint = Integer.parseInt(shown.getId());
            }
            catch (NumberFormatException ignored)
            {}

            index = ReplayStructureHelper.findMatchingReplayIndex(shown, replays, hint);

            if (index < 0 && !replays.isEmpty())
            {
                index = Math.max(0, Math.min(hint, replays.size() - 1));
            }
        }

        Replay current = index < 0 || index >= replays.size() ? null : replays.get(index);

        if (current == shown)
        {
            panel.replayEditor.updateChannelsList();
        }
        else
        {
            panel.replayEditor.setReplay(current, true, false);
        }
    }

    /** @return whether a change reaches the actions of the film: the film itself, the replays of it or one of them, or the clips of the actions */
    private boolean touchesActions(BaseValue value)
    {
        if (value instanceof Film || value instanceof Replay || value instanceof Replays)
        {
            return true;
        }

        while (value != null)
        {
            if (value instanceof Clips clips && clips.getFactory() == BBSMod.getFactoryActionClips())
            {
                return true;
            }

            value = value.getParent();
        }

        return false;
    }

    public static boolean isWorkMetadata(BaseValue value)
    {
        /* The thumbnail and creation timestamp are managed by the editor, not user edits */
        if (value != null && value.getParent() instanceof Film
            && (value.getId().equals("thumbnail") || value.getId().equals("created_at")))
        {
            return true;
        }

        while (value != null)
        {
            if (value.getId().equals("contributors") || value.getId().equals("time_spent_active"))
            {
                return true;
            }

            value = value.getParent();
        }

        return false;
    }

    @Override
    protected void handleValue(BaseValue value)
    {
        if (this.takeBefore != null || RemoteSyncGuard.isApplyingRemoteSync())
        {
            return;
        }

        super.handleValue(value);

        if (this.isReplayActions(value))
        {
            this.syncData.add(value);
            this.actionsTimer.mark();
        }

        if (CollabFilmClientNetwork.isConnected() && !FilmPathResolver.isIgnoredEditPath(value))
        {
            CollabEditSyncQueue.add(value);
            this.actionsTimer.mark();
        }
    }

    @Override
    protected void handleTimers()
    {
        super.handleTimers();

        if (this.actionsTimer.checkReset())
        {
            if (RemoteSyncGuard.isApplyingRemoteSync())
            {
                this.restartPlayback = false;
                this.syncData.clear();
                this.undoPaths.clear();
                CollabEditSyncQueue.clear();

                return;
            }

            UIFilmPanel panel = (UIFilmPanel) this.uiElement;

            if (panel.getData() != null && panel.getData().getEditBinding() == null && ClientNetwork.isIsBBSModOnServer())
            {
                for (BaseValue syncData : this.syncData)
                {
                    ClientNetwork.sendSyncData(panel.getData().getId(), syncData);
                }

                for (DataPath path : this.undoPaths)
                {
                    BaseValue live = FilmPathResolver.resolveValue(panel.getData(), path);

                    if (live != null)
                    {
                        ClientNetwork.sendSyncData(panel.getData().getId(), live);
                    }
                }

                CollabEditSyncQueue.flush(panel);

                if (this.restartPlayback)
                {
                    panel.notifyServer(ActionState.RESTART);
                }
            }

            this.restartPlayback = false;
            this.syncData.clear();
            this.undoPaths.clear();
        }
    }

    private boolean isReplayActions(BaseValue value)
    {
        String path = value.getPath().toString();

        if (
            path.endsWith("/replays") ||
            path.endsWith("/keyframes") ||
            path.contains("/keyframes/x") ||
            path.contains("/keyframes/y") ||
            path.contains("/keyframes/z") ||
            path.contains("/keyframes/item_main_hand") ||
            path.contains("/keyframes/item_off_hand") ||
            path.contains("/keyframes/item_head") ||
            path.contains("/keyframes/item_chest") ||
            path.contains("/keyframes/item_legs") ||
            path.contains("/keyframes/item_feet") ||
            path.endsWith("/relativeOffset") ||
            path.endsWith("/actor") ||
            path.endsWith("/enabled") ||
            path.endsWith("/form")
        ) {
            return true;
        }

        /* Specifically for overwriting full replay like what's done when recording
         * data in the world! */
        if (value.getParent() != null && value.getParent().getId().equals("replays"))
        {
            return true;
        }

        while (value != null)
        {
            if (value instanceof Clips clips && clips.getFactory() == BBSMod.getFactoryActionClips())
            {
                return true;
            }

            value = value.getParent();
        }

        return false;
    }
}
