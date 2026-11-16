package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.collab.film.CollabEditSyncQueue;
import mchorse.bbs_mod.collab.network.CollabCommitClientNetwork;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;

import java.util.function.Supplier;

/**
 * Action bar for creating commits, branching from a selected commit, checking out
 * branches, and reverting the active branch.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public class UICommitActions extends UIElement
{
    private final Supplier<UICommitGraph> graphs;
    private final UITextbox message;
    private final UIButton commit;
    private final UITextbox branch;
    private final UIButton branchCreate;
    private final UIButton branchCheckout;
    private final UIButton revert;

    private String branchBase = "";

    public UICommitActions(Supplier<UICommitGraph> graphs)
    {
        this.graphs = graphs;

        this.message = new UITextbox(FilmCommit.MAX_MESSAGE, (t) ->
        {});
        this.message.placeholder(UIKeys.COLLAB_COMMITS_MESSAGE);

        this.commit = new UIButton(UIKeys.COLLAB_COMMITS_COMMIT, (b) -> this.commit());
        this.branch = new UITextbox(FilmCommit.MAX_BRANCH, (t) ->
        {});
        this.branch.placeholder(UIKeys.COLLAB_COMMITS_BRANCH);
        this.branchCreate = new UIButton(UIKeys.COLLAB_COMMITS_BRANCH_CREATE, (b) -> this.createBranch());
        this.branchCheckout = new UIButton(UIKeys.COLLAB_COMMITS_BRANCH_CHECKOUT, (b) -> this.checkout());
        this.revert = new UIButton(UIKeys.COLLAB_COMMITS_REVERT_SELECTED, (b) -> this.revert());

        this.message.relative(this).x(4).y(4).w(1F, -8).h(18);
        this.commit.relative(this).x(4).y(26).w(1F, -8).h(18);
        this.branch.relative(this).x(4).y(48).w(1F, -8).h(18);
        this.branchCreate.relative(this).x(4).y(70).w(0.5F, -6).h(18);
        this.branchCheckout.relative(this).x(0.5F).y(70).w(0.5F, -6).h(18);
        this.revert.relative(this).x(4).y(92).w(1F, -8).h(18);

        this.add(this.message, this.commit, this.branch, this.branchCreate, this.branchCheckout, this.revert);

        this.update();
    }

    public void wantBranchAt(String commitId)
    {
        this.branchBase = commitId == null ? "" : commitId;

        if (commitId != null)
        {
            FilmCommit commit = FilmCommitClient.commit(this.graphs.get().actionFilm(), commitId);

            if (commit != null && !commit.branch.isEmpty())
            {
                this.branch.setText(commit.branch + "-2");
            }
        }

        this.update();
    }

    public void update()
    {
        UICommitGraph graph = this.graphs.get();
        String film = graph.actionFilm();
        String name = this.branchText();
        UICommitGraph.Node node = graph.selected();
        String target = film.isEmpty() ? "" : graph.commitBranch(film);

        this.commit.setEnabled(!film.isEmpty());
        this.commit.label = target.isEmpty()
            ? UIKeys.COLLAB_COMMITS_COMMIT
            : UIKeys.COLLAB_COMMITS_COMMIT_TO.format(target);
        this.branchCreate.setEnabled(!film.isEmpty() && !name.isEmpty());
        this.branchCheckout.setEnabled(!film.isEmpty() && !name.isEmpty());

        boolean canRevert = CommitUi.canRevert(node);

        this.revert.setEnabled(canRevert);

        if (node != null && !canRevert)
        {
            this.revert.tooltip(UIKeys.COLLAB_COMMITS_REVERT_SAME_BRANCH);
        }
        else
        {
            this.revert.removeTooltip();
        }
    }

    private String branchText()
    {
        String text = this.branch.getText();

        return text == null ? "" : text.trim();
    }

    private void commit()
    {
        UICommitGraph graph = this.graphs.get();
        String film = graph.actionFilm();

        if (film.isEmpty())
        {
            return;
        }

        Film data = CommitUi.liveFilm(film);

        CollabCommitClientNetwork.sendCommitCreate(film, this.message.getText(), graph.commitBranch(film), data);
        CollabEditSyncQueue.markCommitted();
        this.message.setText("");
    }

    private void createBranch()
    {
        String film = this.graphs.get().actionFilm();
        String name = this.branchText();

        if (film.isEmpty() || name.isEmpty())
        {
            return;
        }

        CollabCommitClientNetwork.sendBranchCreate(film, name, this.branchBase);
    }

    private void checkout()
    {
        String film = this.graphs.get().actionFilm();
        String name = this.branchText();

        if (film.isEmpty() || name.isEmpty())
        {
            return;
        }

        CollabEditSyncQueue.flushNow(CommitUi.filmPanel());
        CollabCommitClientNetwork.sendBranchCheckout(film, name);
    }

    private void revert()
    {
        UICommitGraph.Node node = this.graphs.get().selected();
        UIContext context = this.getContext();

        if (node != null && context != null)
        {
            CommitUi.confirmRevert(context, node.filmId, node.layout.commit.id);
        }
    }
}
