package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.groups.GroupPaths;
import mchorse.bbs_mod.film.groups.GroupTree;
import mchorse.bbs_mod.film.groups.ReplayGroups;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.utils.MathUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Group actions of the replay list: put replays in a group, take them out, rename, ungroup and
 * delete a group. The paths and the tree come from the pure classes of {@code film.groups}; every
 * action is one undo step.
 */
public class ReplayGroupController
{
    private final ReplayListActionsHost host;

    public ReplayGroupController(ReplayListActionsHost host)
    {
        this.host = host;
    }

    /** Wraps the selected replays in a new group (an empty one at the root when nothing is selected). */
    public void addGroup()
    {
        Film film = this.host.getFilm();

        if (film == null)
        {
            return;
        }

        List<Replay> selected = new ArrayList<>(this.host.getSelectedReplays());
        Replay[] created = {null};

        this.edit(film, () ->
        {
            Replay first = selected.isEmpty() ? null : selected.get(0);
            Replay group = film.replays.addReplay();
            String parent = first == null ? "" : first.group.get();

            group.isGroup.set(true);
            group.ensureUid();
            group.label.set(UIKeys.SCENE_REPLAYS_GROUP_DEFAULT_NAME.get());
            group.group.set(parent);

            if (first != null)
            {
                group.category.set(first.category.get());
            }

            String path = GroupPaths.child(parent, group.uid.get());

            for (Replay replay : selected)
            {
                replay.group.set(path);
            }

            /* The group takes the place of its first member in the list */
            List<Replay> all = film.replays.getList();
            int from = all.indexOf(group);
            int to = first == null ? from : all.indexOf(first);

            if (to >= 0 && to < from)
            {
                film.replays.move(from, to);
            }

            created[0] = group;
        });

        this.host.collapsedGroups().remove(GroupPaths.child(created[0].group.get(), created[0].uid.get()));
        this.afterChange(selected);
    }

    /** Asks for a name and gives it to the group. */
    public void rename(Replay group)
    {
        if (group == null || !group.isGroup.get() || this.host.getContext() == null)
        {
            return;
        }

        UITextbox box = new UITextbox(1000, (s) -> {});

        box.setText(group.label.get());

        UIConfirmOverlayPanel panel = new UIConfirmOverlayPanel(UIKeys.SCENE_REPLAYS_CONTEXT_RENAME_GROUP, IKey.EMPTY, (ok) ->
        {
            String name = box.getText().trim();

            if (ok && !name.isEmpty())
            {
                group.label.set(name);
                this.afterChange(this.host.getSelectedReplays());
            }
        });

        box.relative(panel.confirm).y(-1F, -5).w(1F).h(20);
        panel.confirm.w(1F, -10);
        panel.content.add(box);

        UIOverlay.addOverlay(this.host.getContext(), panel);
    }

    /** The members of the group go up one level and the group goes away. */
    public void ungroup(Replay group)
    {
        Film film = this.host.getFilm();
        int index = film == null || group == null ? -1 : film.replays.getList().indexOf(group);

        if (index < 0 || !group.isGroup.get())
        {
            return;
        }

        List<Replay> selected = new ArrayList<>(this.host.getSelectedReplays());

        this.edit(film, () ->
        {
            GroupTree tree = ReplayGroups.tree(film.replays.getList());
            String old = tree.fullPath(index);
            String parent = group.group.get();

            for (int below : tree.descendantsOf(index))
            {
                Replay replay = film.replays.getList().get(below);

                replay.group.set(GroupPaths.reparent(replay.group.get(), old, parent));
            }

            film.replays.remove(group);
        });

        this.host.collapsedGroups().clear();
        this.afterChange(selected);

        if (this.host.getPanel().replayEditor.getReplay() == group)
        {
            List<Replay> remaining = film.replays.getList();

            this.host.setActiveReplay(remaining.isEmpty() ? null : remaining.get(MathUtils.clamp(index, 0, remaining.size() - 1)));
        }
    }

    /** The group and everything inside it are removed. */
    public void delete(Replay group)
    {
        Film film = this.host.getFilm();
        int index = film == null || group == null ? -1 : film.replays.getList().indexOf(group);

        if (index < 0 || !group.isGroup.get())
        {
            return;
        }

        this.edit(film, () ->
        {
            GroupTree tree = ReplayGroups.tree(film.replays.getList());
            List<Replay> doomed = new ArrayList<>();

            doomed.add(group);

            for (int below : tree.descendantsOf(index))
            {
                doomed.add(film.replays.getList().get(below));
            }

            for (Replay replay : doomed)
            {
                film.replays.remove(replay);
            }
        });

        this.host.collapsedGroups().clear();
        this.afterChange(List.of());

        List<Replay> remaining = film.replays.getList();

        if (remaining.isEmpty())
        {
            this.host.setActiveReplay(null);
        }
        else
        {
            this.host.setActiveReplay(remaining.get(MathUtils.clamp(index, 0, remaining.size() - 1)));
        }

        this.host.syncStructureSnapshot();
    }

    /** Takes the replays out of their group, one level up. */
    public void leave(List<Replay> replays)
    {
        Film film = this.host.getFilm();

        if (film == null || replays.isEmpty())
        {
            return;
        }

        List<Replay> selected = new ArrayList<>(replays);

        this.edit(film, () ->
        {
            for (Replay replay : selected)
            {
                if (!replay.group.get().isEmpty())
                {
                    replay.group.set(GroupPaths.parent(replay.group.get()));
                }
            }
        });

        this.afterChange(selected);
    }

    /** Dragging replays onto a group row puts them inside it, unless that would put a group in itself. */
    public void dropInto(Replay group, List<Replay> dragged)
    {
        Film film = this.host.getFilm();
        int index = film == null || group == null ? -1 : film.replays.getList().indexOf(group);

        if (index < 0 || !group.isGroup.get() || group.uid.get().isEmpty())
        {
            return;
        }

        List<Replay> selected = new ArrayList<>(dragged);
        String path = GroupPaths.child(group.group.get(), group.uid.get());

        this.edit(film, () ->
        {
            for (Replay replay : selected)
            {
                if (!replay.isGroup.get())
                {
                    replay.group.set(path);
                }
            }
        });

        this.host.collapsedGroups().remove(path);
        this.afterChange(selected);
    }

    private void edit(Film film, Runnable change)
    {
        film.preNotify(IValueListener.FLAG_UNMERGEABLE);

        try
        {
            change.run();
        }
        finally
        {
            film.postNotify(IValueListener.FLAG_UNMERGEABLE);
        }
    }

    private void afterChange(List<Replay> selection)
    {
        this.host.refreshReplayList();
        this.host.restoreReplaySelection(selection);
        this.host.updateFilmEditor();
        this.host.syncStructureSnapshot();
    }
}
