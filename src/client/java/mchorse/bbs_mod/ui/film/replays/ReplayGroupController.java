package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.groups.GroupPaths;
import mchorse.bbs_mod.film.groups.GroupTree;
import mchorse.bbs_mod.film.groups.ReplayGroups;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayCopies;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.Collections;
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

    /** Deterministic default accent color from a group name (matching the former category style). */
    public static int defaultColor(String label)
    {
        String normalized = label == null ? "" : label.trim();

        if (normalized.isEmpty())
        {
            return BBSSettings.primaryColor(Colors.A100);
        }

        float hue = Math.abs(normalized.hashCode() % 360) / 360F;

        return Colors.HSVtoRGB(hue, 0.62F, 0.92F).getARGBColor() | Colors.A100;
    }

    /** Effective ARGB accent color of a group: custom {@link Replay#groupColor} if set, otherwise automatic by name. */
    public static int getColor(Replay group)
    {
        if (group == null)
        {
            return BBSSettings.primaryColor(Colors.A100);
        }

        int custom = group.groupColor.get();

        if (custom != 0)
        {
            return (custom & 0x00FFFFFF) | Colors.A100;
        }

        return defaultColor(group.label.get());
    }

    public static boolean hasCustomColor(Replay group)
    {
        return group != null && group.groupColor.get() != 0;
    }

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
        List<Replay> content = this.contentOf(group);

        if (content.isEmpty())
        {
            return;
        }

        MapType map = new MapType();
        ListType list = new ListType();

        content.forEach((replay) -> list.add(replay.toData()));
        map.put("replays", list);
        map.put(ReplayCopies.PLACES, ReplayCopies.writePlaces(content, this.host.getFilm().replays.getList()));

        Window.setClipboard(map, CLIPBOARD_KEY);
    }

    /** Makes a copy of the group and its content, next to it, in the same group. */
    public void duplicate(Replay group)
    {
        List<Replay> content = this.contentOf(group);
        List<BaseType> data = new ArrayList<>();
        List<Integer> places = new ArrayList<>();

        for (Replay replay : content)
        {
            data.add(replay.toData());
            places.add(this.host.getFilm().replays.getList().indexOf(replay));
        }

        if (!data.isEmpty())
        {
            this.insert(data, places);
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
                this.insert(data, ReplayCopies.readPlaces(clipboard));
            }
        }
    }

    /** A group and every replay below it, in the order of the list. */
    private List<Replay> contentOf(Replay group)
    {
        Film film = this.host.getFilm();
        List<Replay> content = new ArrayList<>();
        int index = film == null || group == null ? -1 : film.replays.getList().indexOf(group);

        if (index < 0 || !group.isGroup.get())
        {
            return content;
        }

        content.add(group);

        for (int below : ReplayGroups.tree(film.replays.getList()).descendantsOf(index))
        {
            content.add(film.replays.getList().get(below));
        }

        return content;
    }

    /**
     * Adds replays from their data with new ids: every group gets a new id and the paths follow it.
     *
     * @param places where they were in their film, or nothing when it is not known
     */
    private void insert(List<BaseType> data, List<Integer> places)
    {
        Film film = this.host.getFilm();

        if (film == null)
        {
            return;
        }

        List<Replay> created = new ArrayList<>();

        this.edit(film, () ->
        {
            ReplayCopies copies = new ReplayCopies(data, places, film.replays.getList());

            for (int i = 0; i < copies.size(); i++)
            {
                Replay replay = film.replays.addReplay();

                copies.read(i, replay);

                if (replay.isGroup.get())
                {
                    replay.ensureUid();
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
                String path = replay.group.get();

                /* A path that goes through a group the film does not have is a path to nowhere */
                replay.group.set(groups.containsAll(GroupPaths.ids(path)) ? path : "");
            }
        });

        this.afterChange(created);
        this.host.syncStructureSnapshot();
    }

    public boolean hasGroups()
    {
        Film film = this.host.getFilm();

        if (film == null)
        {
            return false;
        }

        for (Replay replay : film.replays.getList())
        {
            if (replay.isGroup.get())
            {
                return true;
            }
        }

        return false;
    }

    public void toggleEnabled(Replay group)
    {
        if (group == null || !group.isGroup.get())
        {
            return;
        }

        group.enabled.set(!group.enabled.get());
        this.host.updateFilmEditor();
        this.host.syncStructureSnapshot();
    }

    public void selectMembers(Replay group)
    {
        Film film = this.host.getFilm();

        if (film == null || group == null || !group.isGroup.get())
        {
            return;
        }

        List<Replay> all = film.replays.getList();
        int index = all.indexOf(group);

        if (index < 0)
        {
            return;
        }

        GroupTree tree = ReplayGroups.tree(all);
        String groupPath = tree.fullPath(index);
        List<Replay> members = new ArrayList<>();

        this.host.collapsedGroups().remove(groupPath);

        for (int below : tree.descendantsOf(index))
        {
            Replay candidate = all.get(below);

            if (candidate.isGroup.get())
            {
                this.host.collapsedGroups().remove(tree.fullPath(below));
            }
            else
            {
                members.add(candidate);
            }
        }

        this.host.refreshReplayList();
        this.host.restoreReplaySelection(members);
    }

    public void openColorOverlay(Replay group)
    {
        if (group == null || !group.isGroup.get() || this.host.getContext() == null)
        {
            return;
        }

        int initial = getColor(group);
        int[] chosen = { initial };
        UIColor colorField = new UIColor((c) -> chosen[0] = c);

        colorField.setColor(initial);

        UIConfirmOverlayPanel panel = new UIConfirmOverlayPanel(
            UIKeys.SCENE_REPLAYS_GROUP_COLOR_TITLE,
            UIKeys.SCENE_REPLAYS_GROUP_COLOR_DESCRIPTION,
            (ok) ->
            {
                if (colorField.picker.hasParent())
                {
                    colorField.picker.removeFromParent();
                }

                if (ok)
                {
                    group.groupColor.set((chosen[0] & 0x00FFFFFF) | Colors.A100);
                    this.afterChange(this.host.getSelectedReplays());
                }
            }
        );

        colorField.relative(panel.confirm).y(-1F, -5).w(1F).h(20);
        panel.confirm.w(1F, -10);
        panel.content.add(colorField);

        UIOverlay.addOverlay(this.host.getContext(), panel);
    }

    public void resetColor(Replay group)
    {
        if (group == null || !group.isGroup.get())
        {
            return;
        }

        group.groupColor.set(0);
        this.afterChange(this.host.getSelectedReplays());
    }

    public void openMoveToGroupContextMenu()
    {
        Film film = this.host.getFilm();
        UIContext context = this.host.getContext();

        if (film == null || context == null)
        {
            return;
        }

        List<Replay> selected = new ArrayList<>(this.host.getSelectedReplays());

        if (selected.isEmpty())
        {
            return;
        }

        List<Replay> all = film.replays.getList();
        GroupTree tree = ReplayGroups.tree(all);
        List<Integer> orderedGroups = new ArrayList<>();

        for (int i = 0; i < all.size(); i++)
        {
            if (tree.parentOf(i) == -1)
            {
                this.collectGroupsDfs(tree, all, i, orderedGroups);
            }
        }

        context.replaceContextMenu((sub) ->
        {
            sub.action(Icons.ARROW_DOWN, UIKeys.SCENE_REPLAYS_GROUP_ROOT, () -> this.leave(selected));

            for (int idx : orderedGroups)
            {
                Replay candidate = all.get(idx);
                int depth = GroupPaths.depth(candidate.group.get());
                String prefix = depth > 0 ? "  ".repeat(depth) : "";
                String name = prefix + UIReplayList.groupName(candidate);

                sub.action(Icons.FOLDER, IKey.raw(name), () -> this.dropInto(candidate, selected));
            }
        });
    }

    private void collectGroupsDfs(GroupTree tree, List<Replay> all, int index, List<Integer> out)
    {
        if (!all.get(index).isGroup.get())
        {
            return;
        }

        out.add(index);

        for (int child : tree.childrenOf(index))
        {
            this.collectGroupsDfs(tree, all, child, out);
        }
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
