package mchorse.bbs_mod.api.client.editor;

import mchorse.bbs_mod.api.values.ValueTreeDiff;
import mchorse.bbs_mod.api.values.ValueTreeDiff.Change;
import mchorse.bbs_mod.collab.film.CollabFilmSyncClient;
import mchorse.bbs_mod.collab.film.FilmSyncPaths;
import mchorse.bbs_mod.collab.presence.CollabPresenceClient;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.ui.film.UIClipsPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.utils.UIFilmUndoHandler;
import mchorse.bbs_mod.utils.clips.Clips;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * One edit of the open film made by an addon: it is made on a copy, and what it changed is applied to the film as one
 * step of the history. The history is submitted the way the editor does it, which also tells the server and the
 * collaborators.
 */
final class FilmEditTransaction
{
    private final UIFilmPanel panel;
    private final Film film;

    static Film copy(Film film)
    {
        Film copy = new Film();

        copy.setId(film.getId());
        copy.fromData(film.toData().copy());

        return copy;
    }

    FilmEditTransaction(UIFilmPanel panel)
    {
        this.panel = panel;
        this.film = panel.getData();
    }

    /** @return the paths of the values that changed, relative to the film */
    List<List<String>> run(Consumer<Film> edit)
    {
        BaseType before = this.film.toData().copy();
        Film draft = copy(this.film);
        /* A copy of the draft and not of the film: what loading a film fixes or generates is the same in both, and it is not an edit */
        Film baseline = copy(draft);

        edit.accept(draft);

        if (this.panel.getData() != this.film || !before.equals(this.film.toData()))
        {
            throw new FilmEditorException(FilmEditorException.Reason.CONFLICT, "The open film changed during the edit");
        }

        List<Change> changes = ValueTreeDiff.collect(this.film, baseline, draft);

        if (changes.isEmpty())
        {
            return List.of();
        }

        List<List<String>> paths = new ArrayList<>();

        for (Change change : changes)
        {
            paths.add(List.copyOf(FilmSyncPaths.relative(change.target().getPathSegments(), this.film.getId())));
        }

        this.commit(changes, paths);

        return paths;
    }

    private void commit(List<Change> changes, List<List<String>> paths)
    {
        UIFilmUndoHandler history = this.panel.getUndoHandler();
        Replay replay = this.panel.replayEditor.getReplay();
        int replayIndex = CollabPresenceClient.getCurrentReplayIndex(this.panel, this.film);
        List<Integer> cameraSelection = CollabFilmSyncClient.copyClipSelection(this.panel.cameraEditor);
        List<Integer> actionSelection = CollabFilmSyncClient.copyClipSelection(this.panel.actionEditor);

        /* What the user was doing stays a step of its own */
        history.submitUndo();
        history.getUndoManager().markLastUndoNoMerging();

        try
        {
            this.apply(changes);
        }
        finally
        {
            try
            {
                CollabFilmSyncClient.refreshEditor(this.panel, paths, replay, replayIndex);
                this.refreshEditors(changes, cameraSelection, actionSelection);
            }
            finally
            {
                /* After the refresh, so a redo brings back the editors as they are now. With the edit rolled back nothing differs and there is no step */
                history.submitUndo();
            }
        }
    }

    private void apply(List<Change> changes)
    {
        List<Change> applied = new ArrayList<>();

        try
        {
            for (Change change : changes)
            {
                BaseType previous = change.target().toData();

                change.target().preNotify(IValueListener.FLAG_UNMERGEABLE);
                applied.add(new Change(change.target(), previous == null ? null : previous.copy()));
                change.target().fromData(change.data());
                change.target().postNotify(IValueListener.FLAG_UNMERGEABLE);
            }
        }
        catch (RuntimeException failure)
        {
            for (int i = applied.size() - 1; i >= 0; i--)
            {
                try
                {
                    applied.get(i).target().fromData(applied.get(i).data());
                }
                catch (RuntimeException rollback)
                {
                    failure.addSuppressed(rollback);
                }
            }

            throw failure;
        }
    }

    /** The clip panels and the keyframe editors hold objects that loading the changed values may have replaced */
    private void refreshEditors(List<Change> changes, List<Integer> cameraSelection, List<Integer> actionSelection)
    {
        boolean replaced = changes.stream().anyMatch((change) -> change.target() instanceof Clips);

        if (replaced)
        {
            this.restoreClip(this.panel.cameraEditor, cameraSelection);
            this.restoreClip(this.panel.actionEditor, actionSelection);
        }

        this.panel.fillData();

        if (this.panel.replayEditor.keyframeEditor != null && this.panel.replayEditor.keyframeEditor.view != null)
        {
            this.panel.replayEditor.keyframeEditor.view.getGraph().pickSelected();
        }
    }

    private void restoreClip(UIClipsPanel editor, List<Integer> selection)
    {
        Clips clips = editor.clips.getClips();

        /* The panel of the old object is always closed: it would edit a clip that is not in the film any more */
        editor.clips.embedView(null);
        editor.pickClip(null);

        if (clips != null)
        {
            CollabFilmSyncClient.restoreClipSelection(editor, selection.stream().filter((index) -> clips.get(index) != null).toList());
        }
    }
}
