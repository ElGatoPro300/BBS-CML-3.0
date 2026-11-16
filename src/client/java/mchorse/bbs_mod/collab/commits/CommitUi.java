package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.collab.film.CollabEditSyncQueue;
import mchorse.bbs_mod.collab.film.CollabFilmCache;
import mchorse.bbs_mod.collab.network.CollabCommitClientNetwork;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/**
 * Shared client commit UI helpers: navigation to history views, context menu actions,
 * localized auto-commit summaries, and rollback/squash/rename dialogs.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CommitUi
{
    private static UIDashboard dashboard;

    public static void install(UIDashboard dashboard)
    {
        CommitUi.dashboard = dashboard;
    }

    public static UIFilmPanel filmPanel()
    {
        return dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);
    }

    public static Film liveFilm(String filmId)
    {
        if (filmId == null || filmId.isEmpty())
        {
            return null;
        }

        UIFilmPanel panel = filmPanel();
        Film film = panel == null ? null : panel.getData();

        return film != null && filmId.equals(film.getId()) ? film : null;
    }

    public static boolean openFilm(String filmId)
    {
        if (dashboard == null)
        {
            return false;
        }

        UICommitsPanel history = dashboard.getPanel(UICommitsPanel.class);

        if (history == null)
        {
            return false;
        }

        dashboard.setPanel(history);
        history.focusFilm(filmId == null ? "" : filmId);
        history.requestAll();

        return true;
    }

    public static String displayMessage(FilmCommit commit)
    {
        if (commit == null)
        {
            return "";
        }

        if (commit.message != null && !commit.message.isEmpty())
        {
            if ("\u0001coop".equals(commit.message))
            {
                return UIKeys.COLLAB_COMMITS_AUTO_COOP.get();
            }

            if (commit.message.startsWith("\u0001coop_switch:"))
            {
                return UIKeys.COLLAB_COMMITS_AUTO_COOP_SWITCH.format(commit.message.substring("\u0001coop_switch:".length())).get();
            }

            return commit.message;
        }

        if (commit.kind == FilmCommit.KIND_IMPORT)
        {
            return UIKeys.COLLAB_COMMITS_AUTO_IMPORT.get();
        }

        if (commit.kind == FilmCommit.KIND_REVERT)
        {
            return UIKeys.COLLAB_COMMITS_AUTO_REVERT.get();
        }

        MapType stats = commit.stats;

        if (stats == null)
        {
            return UIKeys.COLLAB_COMMITS_AUTO_SAVED.get();
        }

        MapType clips = stats.getMap("clips", null);
        int added = clips == null ? 0 : clips.getInt("added");
        int removed = clips == null ? 0 : clips.getInt("removed");
        int modified = clips == null ? 0 : clips.getInt("modified");
        int kfChanged = stats.getInt("kf_added") + stats.getInt("kf_removed") + stats.getInt("kf_modified");

        if (added + removed + modified + kfChanged == 0)
        {
            return UIKeys.COLLAB_COMMITS_AUTO_SAVED.get();
        }

        return UIKeys.COLLAB_COMMITS_AUTO_SUMMARY.format(added, removed, modified, kfChanged).get();
    }

    public static void fillGraphContextMenu(ContextMenuManager menu, UIContext context, UICommitGraph graph, UICommitActions actions, boolean includeBranchHere)
    {
        if (context == null || graph == null)
        {
            return;
        }

        UICommitGraph.Node node = graph.nodeAt(context.mouseX, context.mouseY);

        if (node == null)
        {
            return;
        }

        String filmId = node.filmId;
        String commitId = node.layout.commit.id;
        String shortId = node.layout.commit.shortId();
        String branch = node.layout.commit.branch;

        menu.action(Icons.EDIT, UIKeys.COLLAB_COMMITS_RENAME.format(shortId), () -> renameCommit(context, filmId, commitId));

        if (canRevert(node))
        {
            menu.action(Icons.UNDO, UIKeys.COLLAB_COMMITS_REVERT, () -> confirmRevert(context, filmId, commitId));
        }

        if (canSquash(node))
        {
            menu.action(Icons.TREE, UIKeys.COLLAB_COMMITS_SQUASH.format(shortId), () -> confirmSquash(context, filmId, commitId));
        }

        if (includeBranchHere && actions != null)
        {
            menu.action(Icons.ADD, UIKeys.COLLAB_COMMITS_BRANCH_HERE.format(shortId), () -> actions.wantBranchAt(commitId));
        }

        if (!branch.isEmpty())
        {
            menu.action(Icons.RIGHTLOAD, UIKeys.COLLAB_COMMITS_BRANCH_CHECKOUT_HERE.format(branch), () ->
            {
                CollabEditSyncQueue.flushNow(filmPanel());
                CollabCommitClientNetwork.sendBranchCheckout(filmId, branch);
            });
        }

        menu.action(Icons.COLOR, UIKeys.COLLAB_COMMITS_COLOR.format(shortId),
            () -> graph.openCommitColor(context, filmId, commitId, node.layout.x, node.layout.y));
    }

    public static boolean canRevert(UICommitGraph.Node node)
    {
        if (node == null || node.layout.commit == null)
        {
            return false;
        }

        String current = currentBranch(node.filmId);

        return current.isEmpty() || node.layout.commit.branch.isEmpty() || node.layout.commit.branch.equals(current);
    }

    public static boolean canSquash(UICommitGraph.Node node)
    {
        return canRevert(node) && node.layout.active && !node.layout.tip;
    }

    public static void confirmSquash(UIContext context, String filmId, String commitId)
    {
        FilmCommit commit = FilmCommitClient.commit(filmId, commitId);
        String current = currentBranch(filmId);

        if (commit == null || (!current.isEmpty() && !commit.branch.isEmpty() && !commit.branch.equals(current)))
        {
            return;
        }

        UIOverlay.addOverlay(context, new UICommitRollbackOverlay(UIKeys.COLLAB_COMMITS_SQUASH_TITLE, UIKeys.COLLAB_COMMITS_SQUASH_MESSAGE)
            .choice(UIKeys.COLLAB_COMMITS_SQUASH_CONFIRM, () -> CollabCommitClientNetwork.sendCommitSquash(filmId, commitId))
            .build());
    }

    public static void renameCommit(UIContext context, String filmId, String commitId)
    {
        if (context == null || filmId == null || commitId == null)
        {
            return;
        }

        FilmCommit commit = FilmCommitClient.commit(filmId, commitId);

        if (commit == null)
        {
            return;
        }

        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
            UIKeys.COLLAB_COMMITS_RENAME_TITLE,
            UIKeys.COLLAB_COMMITS_RENAME_MESSAGE,
            (text) ->
            {
                String message = text == null ? "" : text.trim();

                if (!message.isEmpty() && !message.equals(commit.message))
                {
                    CollabCommitClientNetwork.sendCommitRename(filmId, commitId, message);
                }
            }
        );

        panel.text.textbox.setLength(FilmCommit.MAX_MESSAGE);
        panel.text.setText(commit.message);
        UIOverlay.addOverlay(context, panel);
    }

    public static void confirmRevert(UIContext context, String filmId, String commitId)
    {
        FilmCommit commit = FilmCommitClient.commit(filmId, commitId);
        String current = currentBranch(filmId);

        if (commit != null && !commit.branch.isEmpty() && !current.isEmpty() && !commit.branch.equals(current))
        {
            return;
        }

        UIOverlay.addOverlay(context, new UICommitRollbackOverlay(UIKeys.COLLAB_COMMITS_REVERT_TITLE, UIKeys.COLLAB_COMMITS_REVERT_MESSAGE)
            .choice(UIKeys.COLLAB_COMMITS_REVERT_DELETE, () -> CollabCommitClientNetwork.sendCommitRevert(filmId, commitId, FilmCommitService.RESET_DELETE))
            .choice(UIKeys.COLLAB_COMMITS_REVERT_KEEP, () -> CollabCommitClientNetwork.sendCommitRevert(filmId, commitId, FilmCommitService.RESET_KEEP))
            .build());
    }

    public static void showRejected(int reason)
    {
        UIFilmPanel films = filmPanel();
        UIContext context = films == null ? null : films.getContext();

        if (context == null)
        {
            return;
        }

        IKey message = reason == 0 ? UIKeys.COLLAB_COMMITS_REJECT_NONE : UIKeys.COLLAB_COMMITS_REJECT_FAILED;

        UIOverlay.addOverlay(context, new UIMessageOverlayPanel(UIKeys.COLLAB_COMMITS_REJECT_TITLE, message));
    }

    private static String currentBranch(String filmId)
    {
        String branch = CollabFilmCache.getFilmBranch(filmId);

        if (!branch.isEmpty())
        {
            return branch;
        }

        FilmCommitClient.Graph graph = FilmCommitClient.graph(filmId);

        return graph == null ? "" : graph.current;
    }

    private CommitUi()
    {}
}
