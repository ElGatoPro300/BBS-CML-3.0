package mchorse.bbs_mod.collab.film;

import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.utils.undo.ValueChangeUndo;
import mchorse.bbs_mod.utils.undo.CompoundUndo;
import mchorse.bbs_mod.utils.undo.IUndo;

import java.util.ArrayList;
import java.util.List;

/**
 * Optimistic undo/redo broadcaster paired with server-side compare-and-set validation
 * in {@code CollabUndoServer}.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CollabUndoSync
{
    public static final class UndoChangePayload
    {
        public final List<String> path;
        public final BaseType data;
        public final BaseType expected;

        public UndoChangePayload(List<String> path, BaseType data, BaseType expected)
        {
            this.path = path;
            this.data = data;
            this.expected = expected;
        }
    }

    public static void broadcast(UIFilmPanel panel, boolean redo)
    {
        if (!CollabFilmClientNetwork.isConnected() || panel == null || panel.getData() == null || panel.getUndoHandler() == null)
        {
            return;
        }

        Film film = panel.getData();

        if (film.getEditBinding() != null)
        {
            return;
        }

        int idx = panel.getUndoHandler().getUndoManager().getCurrentUndoIndex() + (redo ? 0 : 1);
        List<IUndo<ValueGroup>> undos = panel.getUndoHandler().getUndoManager().getUndos();

        if (idx < 0 || idx >= undos.size())
        {
            return;
        }

        List<ValueChangeUndo> changes = extractChanges(undos.get(idx));

        if (changes.isEmpty())
        {
            return;
        }

        String filmId = film.getId();
        List<UndoChangePayload> payloads = new ArrayList<>();
        List<BaseValue> claimed = new ArrayList<>();

        for (ValueChangeUndo change : changes)
        {
            List<String> path = new ArrayList<>(change.name.strings);
            BaseValue value = FilmPathResolver.resolveValue(film, change.name);
            BaseType postImage = redo ? change.newValue : change.oldValue;
            BaseType preImage = redo ? change.oldValue : change.newValue;

            if (postImage == null || preImage == null)
            {
                continue;
            }

            if (FilmPathResolver.isServerTracked(path) && value != null && CollabEditSyncQueue.contains(value))
            {
                /* Flush the still-queued post-edit snapshot before sending the rollback so
                 * the server validates against our own edit rather than a stale baseline. */
                CollabFilmClientNetwork.sendFilmDataPayload(filmId, path, preImage);
            }

            if (value != null)
            {
                claimed.add(value);
            }

            payloads.add(new UndoChangePayload(path, postImage, preImage));
        }

        if (payloads.isEmpty())
        {
            return;
        }

        CollabEditSyncQueue.removeAll(claimed);
        CollabFilmClientNetwork.sendUndoSync(filmId, payloads);
    }

    private static List<ValueChangeUndo> extractChanges(IUndo<ValueGroup> entry)
    {
        List<ValueChangeUndo> changes = new ArrayList<>();

        if (entry instanceof CompoundUndo<?> compound)
        {
            for (IUndo<?> child : compound.getUndos())
            {
                if (child instanceof ValueChangeUndo valueUndo)
                {
                    changes.add(valueUndo);
                }
            }
        }
        else if (entry instanceof ValueChangeUndo valueUndo)
        {
            changes.add(valueUndo);
        }

        return changes;
    }

    private CollabUndoSync()
    {}
}
