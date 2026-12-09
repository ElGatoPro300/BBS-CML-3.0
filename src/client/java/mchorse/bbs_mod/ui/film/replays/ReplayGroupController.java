package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.groups.GroupPaths;
import mchorse.bbs_mod.film.groups.GroupTree;
import mchorse.bbs_mod.film.groups.ReplayGroups;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.utils.MathUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Group actions of the replay list: put replays in a group, take them out, rename, ungroup and
 * delete a group. The paths and the tree come from the pure classes of {@code film.groups}; every
 * action is one undo step.
 */
public class ReplayGroupController
{
    /** The key the copied group is kept in on the clipboard. */
    public static final String CLIPBOARD_KEY = "_CopyGroup";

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

            this.relocate(film, selected, (replay) -> GroupPaths.child(parent, group.uid.get()));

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
            this.relocate(film, selected, (replay) -> GroupPaths.parent(replay.group.get()));
        });

        this.afterChange(selected);
    }

    /**
     * Puts each replay in the group path the function gives. A group takes everything inside it along
     * (its members hold its full path, which changes with it), and a replay that is inside a group
     * that is moved too stays where it is in it instead of being pulled out.
     */
    private void relocate(Film film, List<Replay> replays, Function<Replay, String> target)
    {
        List<Replay> all = film.replays.getList();
        GroupTree tree = ReplayGroups.tree(all);
        Set<Replay> carried = Collections.newSetFromMap(new IdentityHashMap<>());
        Map<Replay, List<Replay>> inside = new IdentityHashMap<>();

        for (Replay replay : replays)
        {
            int index = all.indexOf(replay);

            if (!replay.isGroup.get() || index < 0)
            {
                continue;
            }

            List<Replay> below = new ArrayList<>();

            for (int i : tree.descendantsOf(index))
            {
                below.add(all.get(i));
                carried.add(all.get(i));
            }

            inside.put(replay, below);
        }

        for (Replay replay : replays)
        {
            String path = target.apply(replay);

            if (carried.contains(replay) || path.equals(replay.group.get()))
            {
                continue;
            }

            String old = GroupPaths.child(replay.group.get(), replay.uid.get());

            replay.group.set(path);

            for (Replay member : inside.getOrDefault(replay, List.of()))
            {
                member.group.set(GroupPaths.reparent(member.group.get(), old, GroupPaths.child(path, replay.uid.get())));
            }
        }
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

    /** Puts a group and everything inside it on the clipboard. */
    public void copy(Replay group)
    {
        List<BaseType> data = this.dataOf(group);

        if (data.isEmpty())
        {
            return;
        }

        MapType map = new MapType();
        ListType list = new ListType();

        data.forEach(list::add);
        map.put("replays", list);

        Window.setClipboard(map, CLIPBOARD_KEY);
    }

    /** Makes a copy of the group and its content, next to it, in the same group. */
    public void duplicate(Replay group)
    {
        List<BaseType> data = this.dataOf(group);

        if (!data.isEmpty())
        {
            this.insert(data);
        }
    }

    /** Pastes the group of the clipboard, at the root unless the groups it was in are still in the film. */
    public void paste(MapType clipboard)
    {
        if (clipboard != null && clipboard.has("replays"))
        {
            List<BaseType> data = new ArrayList<>();

            clipboard.getList("replays").forEach(data::add);

            if (!data.isEmpty())
            {
                this.insert(data);
            }
        }
    }

    /** The data of a group and of every replay below it, in the order of the list. */
    private List<BaseType> dataOf(Replay group)
    {
        Film film = this.host.getFilm();
        List<BaseType> data = new ArrayList<>();
        int index = film == null || group == null ? -1 : film.replays.getList().indexOf(group);

        if (index < 0 || !group.isGroup.get())
        {
            return data;
        }

        data.add(group.toData());

        for (int below : ReplayGroups.tree(film.replays.getList()).descendantsOf(index))
        {
            data.add(film.replays.getList().get(below).toData());
        }

        return data;
    }

    /** Adds replays from their data with new ids: every group gets a new id and the paths follow it. */
    private void insert(List<BaseType> data)
    {
        Film film = this.host.getFilm();

        if (film == null)
        {
            return;
        }

        List<Replay> created = new ArrayList<>();

        this.edit(film, () ->
        {
            Map<String, String> ids = new HashMap<>();

            for (BaseType replayData : data)
            {
                Replay replay = film.replays.addReplay();

                replay.fromData(replayData);
                replay.stableId.set("");

                String old = replay.uid.get();

                replay.uid.set("");

                if (replay.isGroup.get())
                {
                    ids.put(old, replay.ensureUid());
                }

                created.add(replay);
            }

            Set<String> groups = new HashSet<>();

            for (Replay replay : film.replays.getList())
            {
                if (replay.isGroup.get() && !replay.uid.get().isEmpty())
                {
                    groups.add(replay.uid.get());
                }
            }

            for (Replay replay : created)
            {
                String path = GroupPaths.remap(replay.group.get(), ids);

                /* A path that goes through a group the film does not have is a path to nowhere */
                replay.group.set(groups.containsAll(GroupPaths.ids(path)) ? path : "");
            }
        });

        this.afterChange(created);
        this.host.syncStructureSnapshot();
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
