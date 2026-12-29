package mchorse.bbs_mod.api.client.editor;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.Experimental;
import mchorse.bbs_mod.api.client.editor.FilmEditorException.Reason;
import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIScreen;

import net.minecraft.client.MinecraftClient;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Drives the film editor from an addon (a script, an importer, a bridge to an external program) as its user would.
 *
 * <p>Everything here belongs to the client thread, and throws {@link IllegalStateException} on another one: from a
 * thread of your own go through {@code MinecraftClient#submit}. Never wait for a returned future on the client thread;
 * its result comes on that same thread.</p>
 *
 * <p>What cannot be done throws a {@link FilmEditorException}, or completes the future with it, and leaves the film as
 * it was. A callback of a returned future gets it as the cause of a {@code CompletionException}, and
 * {@code CompletableFuture#get} as the cause of an {@code ExecutionException}.</p>
 */
@Experimental
public final class FilmEditorApi
{
    /* State */

    /** @return whether the film editor is on screen, which edits and playback need */
    public static boolean isShowing()
    {
        requireThread();

        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();

        return dashboard != null && UIScreen.getCurrentMenu() == dashboard && dashboard.getPanels().panel instanceof UIFilmPanel;
    }

    /** @return the id of the open film, or null */
    public static String getOpenFilmId()
    {
        requireThread();

        UIFilmPanel panel = findPanel();

        return panel == null || panel.getData() == null ? null : panel.getData().getId();
    }

    /** @return a copy of the open film: changing it does nothing, use {@link #edit(Consumer)} */
    public static Film copyOpenFilm()
    {
        return FilmEditTransaction.copy(requireFilm().getData());
    }

    public static boolean hasUnsavedChanges()
    {
        requireThread();

        UIFilmPanel panel = findPanel();

        return panel != null && panel.hasUnsavedChanges();
    }

    /** @return whether {@link #edit(Consumer)} would be accepted now */
    public static boolean canEdit()
    {
        try
        {
            requireEdit();

            return true;
        }
        catch (FilmEditorException exception)
        {
            return false;
        }
    }

    /* Documents */

    /** The ids of the films of this world or server, with their folders. */
    public static CompletableFuture<List<String>> listFilms()
    {
        requireThread();

        return FilmDocuments.list();
    }

    /** A copy of a saved film, without opening it. Changes of the open film that are not saved yet are not in it. */
    public static CompletableFuture<Film> readFilm(String id)
    {
        requireThread();

        return FilmDocuments.read(Objects.requireNonNull(id)).thenApply(FilmEditTransaction::copy);
    }

    /**
     * Shows a film in the editor, opening the dashboard when it is closed. It is refused while another film has unsaved
     * changes; call {@link #save()} first if they are to be kept.
     */
    public static CompletableFuture<Void> openFilm(String id)
    {
        requireThread();

        return FilmDocuments.open(Objects.requireNonNull(id)).thenApply((film) -> null);
    }

    /** Creates a film with the defaults of the editor, saves it and shows it, under the same rule as {@link #openFilm(String)}. */
    public static CompletableFuture<Void> createFilm(String id)
    {
        requireThread();

        return FilmDocuments.create(Objects.requireNonNull(id)).thenApply((film) -> null);
    }

    /** Gives a film another id, which can put it in another folder. The open film stays open. */
    public static CompletableFuture<Void> renameFilm(String id, String to)
    {
        requireThread();

        return FilmDocuments.rename(Objects.requireNonNull(id), Objects.requireNonNull(to));
    }

    /** Deletes a film without asking the player, which is up to the addon. The open film is closed. */
    public static CompletableFuture<Void> deleteFilm(String id)
    {
        requireThread();

        return FilmDocuments.delete(Objects.requireNonNull(id));
    }

    /** Saves the open film if it has changes. On a server it is sent, not confirmed. */
    public static void save()
    {
        UIFilmPanel panel = requireFilm();

        requireEditable(panel, panel.getData().getId());
        panel.save();
    }

    /* Editing */

    /**
     * Changes the open film. The callback gets a copy to work on, with any class of BBS or with
     * {@link mchorse.bbs_mod.api.film.FilmEdits}; when it returns, what it changed is applied as <b>one</b> step of the
     * history and sent to the server and to the collaborators. If the callback throws, nothing happens to the film.
     *
     * <p>The copy is only good inside of the callback. The film is copied on every call: put related changes in one
     * edit, and do not call it every frame.</p>
     *
     * @return the paths of the values that changed, relative to the film; empty when nothing did
     */
    public static List<List<String>> edit(Consumer<Film> edit)
    {
        Objects.requireNonNull(edit);

        return new FilmEditTransaction(requireEdit()).run(edit);
    }

    public static void undo()
    {
        requireEdit().undo();
    }

    public static void redo()
    {
        requireEdit().redo();
    }

    /* Selection */

    /** @return the index of the picked replay, or -1 */
    public static int getSelectedReplay()
    {
        UIFilmPanel panel = requireFilm();

        return panel.getData().replays.getList().indexOf(panel.replayEditor.getReplay());
    }

    public static void selectReplay(int index)
    {
        UIFilmPanel panel = requireShowing();
        List<Replay> replays = panel.getData().replays.getList();

        panel.replayEditor.setReplay(replays.get(Objects.checkIndex(index, replays.size())));
    }

    /* Playback */

    public static int getTick()
    {
        return requireFilm().getCursor();
    }

    public static void setTick(int tick)
    {
        UIFilmPanel panel = requireShowing();

        requireIdle(panel);
        panel.setCursor(tick);
    }

    public static boolean isPlaying()
    {
        return requireFilm().isRunning();
    }

    public static void setPlaying(boolean playing)
    {
        UIFilmPanel panel = requireShowing();

        requireIdle(panel);

        if (panel.isRunning() != playing)
        {
            panel.togglePlayback();
        }
    }

    /* Requirements */

    static void requireThread()
    {
        if (!MinecraftClient.getInstance().isOnThread())
        {
            throw new IllegalStateException("The film editor belongs to the client thread");
        }
    }

    static UIFilmPanel requireShowing()
    {
        UIFilmPanel panel = requireFilm();

        if (!isShowing())
        {
            throw new FilmEditorException(Reason.EDITOR_CLOSED, "The film editor is not on screen");
        }

        return panel;
    }

    static void requireIdle(UIFilmPanel panel)
    {
        if (BBSModClient.getFilms().getRecorder() != null || panel.recorder.isExporting()
            || (panel.getUndoHandler() != null && panel.getUndoHandler().isTaking()))
        {
            throw new FilmEditorException(Reason.BUSY, "A take or an export is running");
        }
    }

    static void requireEditable(UIFilmPanel panel, String id)
    {
        if (!BbsOpClientState.canEditPanel(panel) || !AssetLockClient.canEdit(AssetLockType.FILM, id))
        {
            throw new FilmEditorException(Reason.READ_ONLY, "The film " + id + " cannot be edited by this player");
        }
    }

    private static UIFilmPanel requireEdit()
    {
        UIFilmPanel panel = requireShowing();

        requireIdle(panel);
        requireEditable(panel, panel.getData().getId());

        if (panel.getData().getEditBinding() != null)
        {
            throw new FilmEditorException(Reason.DELEGATED, "Another addon owns the open film");
        }

        return panel;
    }

    private static UIFilmPanel requireFilm()
    {
        requireThread();

        UIFilmPanel panel = findPanel();

        if (panel == null || panel.getData() == null)
        {
            throw new FilmEditorException(Reason.NO_FILM, "No film is open");
        }

        return panel;
    }

    static UIFilmPanel findPanel()
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();

        return dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);
    }

    private FilmEditorApi()
    {}
}
