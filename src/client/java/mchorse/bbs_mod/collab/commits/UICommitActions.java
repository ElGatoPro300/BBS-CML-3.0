package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.film.CollabEditSyncQueue;
import mchorse.bbs_mod.collab.network.CollabCommitClientNetwork;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.context.UISimpleContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.context.ContextAction;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Supplier;

/**
 * CML 3.0 action bar for committing working-tree edits, switching branches from a live
 * dropdown menu, creating new branches from the selected commit or branch HEAD, and
 * reverting to a selected commit.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public class UICommitActions extends UIElement
{
    public static final int HEIGHT = 140;

    private static final int PAD = 6;
    private static final int ROW_H = 20;
    private static final int GAP = 5;

    private final Supplier<UICommitGraph> graphs;
    private final UITextbox message;
    private final UIButton commit;
    private final UIButton branchSwitch;
    private final UITextbox branch;
    private final UIButton branchCreate;
    private final UIButton revert;

    private String branchBase = "";
    private boolean canCommit;
    private boolean canSwitchBranch;
    private boolean canCreateBranch;
    private boolean canRevertAction;

    public UICommitActions(Supplier<UICommitGraph> graphs)
    {
        this.graphs = graphs;

        this.message = new UITextbox(FilmCommit.MAX_MESSAGE, (t) ->
        {});
        this.message.placeholder(UIKeys.COLLAB_COMMITS_MESSAGE);

        this.commit = new UIButton(UIKeys.COLLAB_COMMITS_COMMIT, (b) -> this.commit());

        this.branchSwitch = new UIButton(UIKeys.COLLAB_COMMITS_BRANCH_CHECKOUT, (b) -> this.openBranchMenu());

        this.branch = new UITextbox(FilmCommit.MAX_BRANCH, (t) -> this.update());
        this.branch.placeholder(UIKeys.COLLAB_COMMITS_BRANCH);

        this.branchCreate = new UIButton(UIKeys.COLLAB_COMMITS_BRANCH_CREATE, (b) -> this.createBranch());
        this.revert = new UIButton(UIKeys.COLLAB_COMMITS_REVERT_SELECTED, (b) -> this.revert());

        int y = PAD;

        this.message.relative(this).x(PAD).y(y).w(1F, -PAD * 2).h(ROW_H);
        y += ROW_H + GAP;

        this.commit.relative(this).x(PAD).y(y).w(1F, -PAD * 2).h(ROW_H);
        y += ROW_H + GAP + 2;

        this.branchSwitch.relative(this).x(PAD).y(y).w(1F, -PAD * 2).h(ROW_H);
        y += ROW_H + GAP;

        this.branch.relative(this).x(PAD).y(y).w(0.56F, -PAD - 2).h(ROW_H);
        this.branchCreate.relative(this).x(0.56F, 2).y(y).w(0.44F, -PAD - 2).h(ROW_H);
        y += ROW_H + GAP + 2;

        this.revert.relative(this).x(PAD).y(y).w(1F, -PAD * 2).h(ROW_H);

        this.add(this.message, this.commit, this.branchSwitch, this.branch, this.branchCreate, this.revert);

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
        List<String> branches = film.isEmpty() ? List.of() : graph.branchesOf(film);

        this.canCommit = !film.isEmpty();
        this.canSwitchBranch = !film.isEmpty() && !branches.isEmpty();
        this.canCreateBranch = !film.isEmpty() && !name.isEmpty();
        this.canRevertAction = CommitUi.canRevert(node);

        this.commit.label = target.isEmpty()
            ? UIKeys.COLLAB_COMMITS_COMMIT
            : UIKeys.COLLAB_COMMITS_COMMIT_TO.format(target);

        if (target.isEmpty())
        {
            this.branchSwitch.label = UIKeys.COLLAB_COMMITS_BRANCH_CHECKOUT;
        }
        else
        {
            this.branchSwitch.label = UIKeys.COLLAB_COMMITS_BRANCH_SELECTOR.format(target, Math.max(1, branches.size()));
        }

        styleActionButton(this.commit, this.canCommit);
        styleActionButton(this.branchSwitch, this.canSwitchBranch);
        styleActionButton(this.branchCreate, this.canCreateBranch);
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

    @Override
    public void render(UIContext context)
    {
        this.renderFieldFrame(context, this.message);
        this.renderFieldFrame(context, this.branch);

        super.render(context);
    }

    private void renderFieldFrame(UIContext context, UITextbox box)
    {
        Area a = box.area;

        if (a.w <= 0 || a.h <= 0)
        {
            return;
        }

        int outline = box.isFocused()
            ? (Colors.A100 | BBSSettings.primaryColor.get())
            : 0x44ffffff;

        context.batcher.box(a.x, a.y, a.ex(), a.ey(), 0x40000000);
        context.batcher.outline(a.x, a.y, a.ex(), a.ey(), outline);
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

    private void openBranchMenu()
    {
        if (!this.canSwitchBranch)
        {
            return;
        }

        UICommitGraph graph = this.graphs.get();
        String film = graph.actionFilm();
        String current = graph.commitBranch(film);
        List<String> branches = graph.branchesOf(film);
        UISimpleContextMenu menu = new UISimpleContextMenu();

        for (String branchName : branches)
        {
            boolean isCurrent = branchName.equals(current);

            menu.actions.add(new ContextAction(
                isCurrent ? Icons.CHECKMARK : Icons.GRAPH,
                IKey.constant(branchName),
                () -> this.checkoutBranch(film, branchName)
            ));
        }

        this.getContext().replaceContextMenu(menu);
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
        if (!this.canCreateBranch)
        {
            return;
        }

        UICommitGraph graph = this.graphs.get();
        String film = graph.actionFilm();
        String name = this.branchText();

        if (film.isEmpty() || name.isEmpty())
        {
            return;
        }

        String base = this.branchBase;

        if (base == null || base.isEmpty())
        {
            UICommitGraph.Node node = graph.selected();

            base = node != null ? node.layout.commit.id : graph.currentCommitId(film);
        }

        CollabCommitClientNetwork.sendBranchCreate(film, name, base);
        this.branchBase = "";
        this.branch.setText("");
        this.update();
    }

    private void checkoutBranch(String film, String name)
    {
        if (film == null || film.isEmpty() || name == null || name.isEmpty())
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
