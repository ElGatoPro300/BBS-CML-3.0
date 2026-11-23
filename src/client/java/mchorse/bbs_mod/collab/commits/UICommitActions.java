package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.film.CollabEditSyncQueue;
import mchorse.bbs_mod.collab.network.CollabCommitClientNetwork;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Supplier;

/**
 * Action bar for creating commits, branching from a selected commit, checking out
 * branches, and reverting the active branch.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public class UICommitActions extends UIElement
{
    public static final int HEIGHT = 118;

    private final Supplier<UICommitGraph> graphs;
    private final UITextbox message;
    private final UIButton commit;
    private final UITextbox branch;
    private final UIButton branchCreate;
    private final UIButton branchCheckout;
    private final UIButton revert;

    private String branchBase = "";
    private boolean canCommit;
    private boolean canBranchAction;
    private boolean canRevertAction;

    public UICommitActions(Supplier<UICommitGraph> graphs)
    {
        this.graphs = graphs;

        this.message = new UITextbox(FilmCommit.MAX_MESSAGE, (t) ->
        {});
        this.message.placeholder(UIKeys.COLLAB_COMMITS_MESSAGE);

        this.commit = new UIButton(UIKeys.COLLAB_COMMITS_COMMIT, (b) -> this.commit());
        this.branch = new UITextbox(FilmCommit.MAX_BRANCH, (t) -> this.update());
        this.branch.placeholder(UIKeys.COLLAB_COMMITS_BRANCH);
        this.branchCreate = new UIButton(UIKeys.COLLAB_COMMITS_BRANCH_CREATE, (b) -> this.createBranch());
        this.branchCheckout = new UIButton(UIKeys.COLLAB_COMMITS_BRANCH_CHECKOUT, (b) -> this.checkout());
        this.revert = new UIButton(UIKeys.COLLAB_COMMITS_REVERT_SELECTED, (b) -> this.revert());

        this.message.relative(this).x(6).y(6).w(1F, -12).h(18);
        this.commit.relative(this).x(6).y(28).w(1F, -12).h(18);
        this.branch.relative(this).x(6).y(50).w(1F, -12).h(18);
        this.branchCreate.relative(this).x(6).y(72).w(0.5F, -8).h(18);
        this.branchCheckout.relative(this).x(0.5F, 2).y(72).w(0.5F, -8).h(18);
        this.revert.relative(this).x(6).y(94).w(1F, -12).h(18);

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

        this.canCommit = !film.isEmpty();
        this.canBranchAction = !film.isEmpty() && !name.isEmpty();
        this.canRevertAction = CommitUi.canRevert(node);

        this.commit.label = target.isEmpty()
            ? UIKeys.COLLAB_COMMITS_COMMIT
            : UIKeys.COLLAB_COMMITS_COMMIT_TO.format(target);

        /* Use muted surface styling instead of UIButton.setEnabled(false) so CML 3.0's disabled lock icon does not overlap button text. */
        styleActionButton(this.commit, this.canCommit);
        styleActionButton(this.branchCreate, this.canBranchAction);
        styleActionButton(this.branchCheckout, this.canBranchAction);
        styleActionButton(this.revert, this.canRevertAction);

        if (node != null && !this.canRevertAction)
        {
            this.revert.tooltip(UIKeys.COLLAB_COMMITS_REVERT_SAME_BRANCH);
        }
        else
        {
            this.revert.removeTooltip();
        }
    }

    private static void styleActionButton(UIButton button, boolean active)
    {
        if (active)
        {
            button.custom = false;
            button.textColor(Colors.WHITE, true);
        }
        else
        {
            int surface = BBSSettings.isSurfaceBlur() ? 0x33000000 : BBSSettings.surfaceRecessed();

            button.color(surface, surface).textColor(Colors.GRAY, false);
        }
    }

    private String branchText()
    {
        String text = this.branch.getText();

        return text == null ? "" : text.trim();
    }

    private void commit()
    {
        if (!this.canCommit)
        {
            return;
        }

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
        if (!this.canBranchAction)
        {
            return;
        }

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
        if (!this.canBranchAction)
        {
            return;
        }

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
        if (!this.canRevertAction)
        {
            return;
        }

        UICommitGraph.Node node = this.graphs.get().selected();
        UIContext context = this.getContext();

        if (node != null && context != null)
        {
            CommitUi.confirmRevert(context, node.filmId, node.layout.commit.id);
        }
    }
}
