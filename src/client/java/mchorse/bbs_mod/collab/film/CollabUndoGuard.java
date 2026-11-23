package mchorse.bbs_mod.collab.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.utils.UIFilmUndoHandler;

/**
 * Seals open local undo transactions before remote sync updates mutate film state,
 * preventing peers' changes from merging into the local player's in-progress undo entry.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CollabUndoGuard
{
    public static void registerPreApplyHook()
    {
        RemoteSyncGuard.setPreApplyHook(CollabUndoGuard::sealOpenFilmUndo);
    }

    public static void sealOpenFilmUndo()
    {
        if (!CollabFilmClientNetwork.isConnected())
        {
            return;
        }

        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();

        if (dashboard == null)
        {
            return;
        }

        UIFilmPanel panel = dashboard.getPanel(UIFilmPanel.class);

        if (panel == null)
        {
            return;
        }

        UIFilmUndoHandler handler = panel.getUndoHandler();

        if (handler == null)
        {
            return;
        }

        handler.flushBeforeRemoteSync();
        CollabEditSyncQueue.flush(panel);

        Film film = panel.getData();

        if (film != null && film.getId() != null)
        {
            handler.getUndoManager().markLastUndoNoMerging();
        }
    }

    private CollabUndoGuard()
    {}
}
