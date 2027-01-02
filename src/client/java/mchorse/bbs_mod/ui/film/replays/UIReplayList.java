package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.collab.coop.CoopSessionClient;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.collab.presence.CollabPresenceClient;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.groups.GroupPaths;
import mchorse.bbs_mod.film.groups.GroupTree;
import mchorse.bbs_mod.film.groups.ReplayCategoryMigration;
import mchorse.bbs_mod.film.groups.ReplayGroups;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayParts;
import mchorse.bbs_mod.film.replays.Replays;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.core.ValueForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.pov.PovHandFormEditor;
import mchorse.bbs_mod.ui.film.pov.PovHeldItemEditor;
import mchorse.bbs_mod.ui.film.replays.process.UIProcessReplaysPanel;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;

import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * This GUI is responsible for drawing replays available in the director thing
 */
public class UIReplayList extends UIList<ReplayListEntry>
{
    /** Width of the collapse chevron zone at the right edge of a group row. */
    static final int GROUP_CHEVRON_ZONE = 18;
    /** Width of the quick visibility eye button next to the chevron on a group row. */
    static final int GROUP_EYE_ZONE = 18;

    public UIFilmPanel panel;
    private final Consumer<Form> formConsumer;
    private final ReplayListHostBridge hostBridge;
    private final ReplayListActions actions;
    private final ReplayListRenderer renderer;

    /** Paths of the groups whose members are hidden. */
    final Set<String> collapsedGroups = new HashSet<>();
    private final ReplayGroupController groups;
    private final ReplayCategoryAnimator groupAnimator = new ReplayCategoryAnimator();

    /** Set while building the context menu when the cursor is on a group row. */
    Replay contextGroup;

    public UIReplayList(Consumer<List<Replay>> callback, Consumer<Form> formConsumer, UIFilmPanel panel)
    {
        super((entries) -> callback.accept(replaysFromEntries(entries)));

        this.formConsumer = formConsumer;
        this.panel = panel;
        this.hostBridge = new ReplayListHostBridge(this);
        this.actions = new ReplayListActions(this.hostBridge);
        this.groups = new ReplayGroupController(this.hostBridge);
        this.renderer = new ReplayListRenderer(this, this.groupAnimator);

        this.multi().sorting();
        new ReplayListContextAndKeys(this, this.actions).register();
    }

    void selectAllReplays()
    {
        if (!this.multi)
        {
            return;
        }

        this.current.clear();

        for (int i = 0; i < this.list.size(); i++)
        {
            ReplayListEntry e = this.list.get(i);

            if (e.isReplay())
            {
                this.current.add(i);
            }
        }

        if (this.callback != null && !this.current.isEmpty())
        {
            this.callback.accept(this.getCurrent());
        }
    }

    @Override
    public UIContextMenu createContextMenu(UIContext context)
    {
        this.contextGroup = null;

        int idx = this.getIndexAtCursor(context);

        if (this.exists(idx))
        {
            ReplayListEntry e = this.list.get(idx);

            if (e.isGroup())
            {
                this.contextGroup = e.replay;
            }
        }

        try
        {
            return super.createContextMenu(context);
        }
        finally
        {
            this.contextGroup = null;
        }
    }

    private static List<Replay> replaysFromEntries(List<ReplayListEntry> entries)
    {
        List<Replay> out = new ArrayList<>();

        for (ReplayListEntry e : entries)
        {
            if (e.isReplay())
            {
                out.add(e.replay);
            }
        }

        return out;
    }

    /**
     * Ensure the replay row is visible and selected (expands any collapsed ancestor groups).
     */
    public void scrollToReplay(Replay replay)
    {
        if (replay == null)
        {
            return;
        }

        String ancestorPath = "";

        for (String id : GroupPaths.ids(replay.group.get()))
        {
            ancestorPath = GroupPaths.child(ancestorPath, id);
            this.collapsedGroups.remove(ancestorPath);
            this.groupAnimator.setExpanded(ancestorPath, true);
        }

        this.refreshReplayList();

        for (int i = 0; i < this.list.size(); i++)
        {
            ReplayListEntry e = this.list.get(i);

            if (e.isReplay() && e.replay == replay)
            {
                this.pick(i);
                this.scroll.setScroll(i * this.scroll.scrollItemSize);

                return;
            }
        }
    }

    void restoreReplaySelection(List<Replay> replays)
    {
        this.current.clear();

        for (Replay r : replays)
        {
            for (int i = 0; i < this.list.size(); i++)
            {
                ReplayListEntry e = this.list.get(i);

                if (e.isReplay() && e.replay == r)
                {
                    this.addIndex(i);

                    break;
                }
            }
        }

        if (this.callback != null && !this.current.isEmpty())
        {
            this.callback.accept(this.getCurrent());
        }
    }

    public List<Replay> getSelectedReplays()
    {
        List<Replay> out = new ArrayList<>();

        for (int i : this.current)
        {
            if (this.exists(i))
            {
                ReplayListEntry e = this.list.get(i);

                if (e.isReplay())
                {
                    out.add(e.replay);
                }
            }
        }

        return out;
    }

    public Replay getSelectedReplayFirst()
    {
        for (int i : this.current)
        {
            if (this.exists(i))
            {
                ReplayListEntry e = this.list.get(i);

                if (e.isReplay())
                {
                    return e.replay;
                }
            }
        }

        return null;
    }

    public boolean hasReplaySelection()
    {
        return this.getSelectedReplayFirst() != null;
    }

    /**
     * Selected replays in current visible list order.
     */
    List<Replay> getSelectedReplaysInViewOrder()
    {
        List<Replay> out = new ArrayList<>();

        for (int i = 0; i < this.list.size(); i++)
        {
            if (!this.current.contains(i))
            {
                continue;
            }

            ReplayListEntry e = this.list.get(i);

            if (e.isReplay())
            {
                out.add(e.replay);
            }
        }

        return out;
    }

    /**
     * Replay index in currently visible replay rows (folder rows ignored).
     */
    int getVisibleReplayIndex(Replay replay)
    {
        int index = 0;

        for (ReplayListEntry e : this.list)
        {
            if (!e.isReplay())
            {
                continue;
            }

            if (e.replay == replay)
            {
                return index;
            }

            index += 1;
        }

        return -1;
    }

    /**
     * Global index of the first selected replay in {@link Film#replays}, or {@code -1}.
     */
    public int getGlobalReplayIndex()
    {
        Replay r = this.getSelectedReplayFirst();
        Film film = this.panel.getData();

        if (r == null || film == null)
        {
            return -1;
        }

        return film.replays.getList().indexOf(r);
    }

    public void refreshReplayList()
    {
        Film film = this.panel.getData();

        if (film == null)
        {
            this.clear();

            return;
        }

        ReplayCategoryMigration.migrate(film);

        List<Replay> all = film.replays.getList();
        GroupTree tree = ReplayGroups.tree(all);
        List<ReplayListEntry> entries = new ArrayList<>();
        Set<String> validGroupPaths = new HashSet<>();

        for (int i = 0; i < all.size(); i++)
        {
            if (tree.parentOf(i) == -1)
            {
                this.addNode(entries, tree, all, i, 0, new int[0], false, validGroupPaths);
            }
        }

        this.collapsedGroups.removeIf((path) -> !validGroupPaths.contains(path));
        this.groupAnimator.retainAll(validGroupPaths);
        this.setList(entries);

        if (this.groupAnimator.isAnimating())
        {
            this.scroll.scrollSize = this.renderer.computeAnimatedScrollSize();
            this.scroll.clamp();
        }
    }

    /** Adds a replay row, or a group row followed by its members unless it is collapsed. */
    private void addNode(
        List<ReplayListEntry> entries,
        GroupTree tree,
        List<Replay> all,
        int index,
        int indent,
        int[] guideColors,
        boolean parentDisabled,
        Set<String> validGroupPaths
    )
    {
        Replay replay = all.get(index);

        if (!replay.isGroup.get())
        {
            entries.add(ReplayListEntry.replay(replay, indent, guideColors, parentDisabled));

            return;
        }

        String path = tree.fullPath(index);
        boolean collapsed = this.collapsedGroups.contains(path);

        validGroupPaths.add(path);
        this.groupAnimator.syncExpanded(path, collapsed);
        entries.add(ReplayListEntry.group(replay, tree.memberCount(index), indent, path, guideColors, parentDisabled));

        if (this.groupAnimator.shouldIncludeChildren(path, this.collapsedGroups))
        {
            int[] childGuides = Arrays.copyOf(guideColors, guideColors.length + 1);
            childGuides[guideColors.length] = ReplayGroupController.getColor(replay);
            boolean childDisabled = parentDisabled || !replay.enabled.get();

            for (int child : tree.childrenOf(index))
            {
                this.addNode(entries, tree, all, child, indent + 12, childGuides, childDisabled, validGroupPaths);
            }
        }
    }

    @Override
    public boolean isSelected()
    {
        return this.hasReplaySelection();
    }

    @Override
    protected boolean sortElements()
    {
        return false;
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.isFiltering())
        {
            return super.subMouseClicked(context);
        }

        if (this.scroll.mouseClicked(context))
        {
            return true;
        }

        if (this.area.isInside(context) && context.mouseButton == 0)
        {
            int index = this.renderer.getReplayEntryIndexAt(context.mouseX, context.mouseY, false);

            if (this.exists(index))
            {
                ReplayListEntry entry = this.list.get(index);

                if (entry.isGroup())
                {
                    int scrollbarW = this.scroll.hasScrollbar() ? this.scroll.getScrollbarWidth() : 0;
                    int rightEdge = this.area.ex() - scrollbarW;

                    /* Chevron at the far right expands/collapses; eye beside it toggles visibility; rest opens timeline */
                    if (context.mouseX >= rightEdge - GROUP_CHEVRON_ZONE)
                    {
                        boolean nowCollapsed;

                        if (this.collapsedGroups.contains(entry.groupPath))
                        {
                            this.collapsedGroups.remove(entry.groupPath);
                            nowCollapsed = false;
                        }
                        else
                        {
                            this.collapsedGroups.add(entry.groupPath);
                            nowCollapsed = true;
                        }

                        this.groupAnimator.setExpanded(entry.groupPath, !nowCollapsed);

                        List<Replay> keep = new ArrayList<>(this.getSelectedReplays());

                        this.refreshReplayList();
                        this.restoreReplaySelection(keep);
                        this.update();
                    }
                    else if (context.mouseX >= rightEdge - GROUP_CHEVRON_ZONE - GROUP_EYE_ZONE)
                    {
                        this.toggleGroupEnabled(entry.replay);
                    }
                    else
                    {
                        this.current.clear();
                        this.panel.replayEditor.setReplay(entry.replay, false, false);
                    }

                    return true;
                }

                this.applySelectionOnClick(index);

                if (this.sorting && entry.isReplay() && this.current.size() == 1)
                {
                    this.dragging = index;
                    this.dragTime = System.currentTimeMillis();
                }

                if (this.callback != null)
                {
                    this.callback.accept(this.getCurrent());

                    return true;
                }
            }
        }

        return super.subMouseClicked(context);
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        if (this.sorting && !this.isFiltering())
        {
            if (this.isDragging())
            {
                int index = this.renderer.getReplayEntryIndexAt(context.mouseX, context.mouseY, true);

                /* Past the last row (empty padding below short lists): move to root. */
                if (index == -2)
                {
                    ReplayListEntry dragged = this.list.get(this.dragging);

                    if (dragged.isReplay() && this.canEditStructure())
                    {
                        this.groups.leave(List.of(dragged.replay));
                    }
                }
                else if (index != this.dragging && this.exists(index))
                {
                    ReplayListEntry a = this.list.get(this.dragging);
                    ReplayListEntry b = this.list.get(index);

                    if (a.isReplay() && b.isGroup() && this.canEditStructure())
                    {
                        this.groups.dropInto(b.replay, List.of(a.replay));
                    }
                    else if (a.isReplay() && b.isReplay())
                    {
                        this.handleSwap(this.dragging, index);
                    }
                }
            }

            this.dragging = -1;
        }

        this.scroll.mouseReleased(context);

        return super.subMouseReleased(context);
    }

    @Override
    protected void handleSwap(int from, int to)
    {
        if (!this.canEditStructure())
        {
            return;
        }

        Film data = this.panel.getData();
        Replays replays = data.replays;
        List<Replay> all = replays.getList();

        ReplayListEntry ef = this.list.get(from);
        ReplayListEntry et = this.list.get(to);

        if (!ef.isReplay() || !et.isReplay())
        {
            return;
        }

        int globalFrom = all.indexOf(ef.replay);
        int globalTo = all.indexOf(et.replay);

        if (globalFrom < 0 || globalTo < 0)
        {
            return;
        }

        Replay value = all.get(globalFrom);

        /* The group change and the move are one undo step */
        data.preNotify(IValueListener.FLAG_UNMERGEABLE);

        ef.replay.group.set(et.replay.group.get());
        replays.move(globalFrom, globalTo);

        data.postNotify(IValueListener.FLAG_UNMERGEABLE);

        this.refreshReplayList();
        this.updateFilmEditor();

        if (CollabFilmClientNetwork.isConnected() && data.getId() != null && !data.getId().isEmpty())
        {
            CollabFilmClientNetwork.sendReplaySwap(data.getId(), globalFrom, globalTo);
        }

        for (int i = 0; i < this.list.size(); i++)
        {
            ReplayListEntry e = this.list.get(i);

            if (e.isReplay() && e.replay == value)
            {
                this.pick(i);

                break;
            }
        }
    }

    void processReplays()
    {
        Replay first = this.getSelectedReplayFirst();

        if (first == null)
        {
            return;
        }

        UIProcessReplaysPanel panel = new UIProcessReplaysPanel(first, this.hostBridge);

        UIOverlay.addOverlay(this.getContext(), panel, 320, 320);
    }

    public void copyReplay()
    {
        this.actions.copyReplay();
    }

    public void cutReplay()
    {
        if (this.hasReplaySelection())
        {
            this.copyReplay();
            this.removeReplay();
        }
    }

    public void pasteReplay(MapType data)
    {
        if (!this.canEditStructure())
        {
            return;
        }

        this.actions.pasteReplay(data);
    }

    public void openFormEditor(ValueForm form, boolean editing, Consumer<Form> consumer)
    {
        this.openFormEditor(form, editing, consumer, replay -> replay.form);
    }

    public void openFormEditor(ValueForm form, boolean editing, Consumer<Form> consumer, Function<Replay, ValueForm> targetForm)
    {
        this.openFormEditor(form.get(), editing, consumer, targetForm, null);
    }

    /**
     * Open the form picker for one specific replay (e.g. a freshly added one), regardless of the list selection.
     */
    public void openFormEditorFor(Replay replay)
    {
        this.openFormEditor(replay.form.get(), false, null, (r) -> r.form, replay);
    }

    public void openPovHandEditor(Replay replay, boolean editing, Consumer<Form> consumer)
    {
        Form initial = replay.pov.hand.baseForm.get();
        UIFormPalette palette = this.openFormEditor(initial == null ? replay.form.get() : initial, editing, consumer,
            selected -> selected.pov.hand.baseForm, null);
        if (palette != null) PovHandFormEditor.configure(palette, hand ->
            PovHeldItemEditor.open(this.getParentContainer(), this.panel, replay,
                new ArrayList<>(this.getSelectedReplays()), hand, this::updateFilmEditor));
    }

    private UIFormPalette openFormEditor(Form initial, boolean editing, Consumer<Form> consumer, Function<Replay, ValueForm> targetForm, Replay onlyReplay)
    {
        if (!BbsOpClientState.canEditPanel(this.panel))
        {
            return null;
        }

        Film film = this.panel.getData();
        String filmId = film == null ? null : film.getId();
        Replay activeReplay = onlyReplay != null ? onlyReplay : this.panel.replayEditor.getReplay();

        if (activeReplay == null)
        {
            List<Replay> selected = this.getSelectedReplays();

            activeReplay = selected.isEmpty() ? null : selected.get(0);
        }

        int lockReplayIndex = film != null && activeReplay != null ? film.replays.getList().indexOf(activeReplay) : -1;

        if (filmId != null && !filmId.isEmpty() && lockReplayIndex >= 0 && CollabPresenceClient.isReplayFormLocked(filmId, lockReplayIndex))
        {
            UIContext ctx = this.getContext();

            if (ctx != null)
            {
                ctx.notifyError(UIKeys.COLLAB_REPLAY_FORM_LOCKED);
            }

            return null;
        }

        UIElement target = this.panel;

        if (this.getRoot() != null)
        {
            target = this.getParentContainer();
        }

        /* The collab sync of the mod (it also runs with the integrated server of a world) can replace the replays of the film with fresh ones while the palette is open: the replay is looked up again by its
         * position in the film each time a form is picked, and the structure is synced only after the form is in (a snapshot sent with no form came back later and wiped it) */
        int onlyIndex = onlyReplay == null || film == null ? -1 : film.replays.getList().indexOf(onlyReplay);

        /* The editor hands over the same object from when it opens: with it again, what the replay has was edited, and not changed for another one */
        Form[] last = new Form[1];

        UIFormPalette palette = UIFormPalette.open(target, editing, initial, (f) ->
        {
            boolean edited = f != null && f == last[0];

            last[0] = f;

            Replay only = this.currentReplay(onlyReplay, onlyIndex);
            List<Replay> targets = onlyReplay != null ? (only == null ? List.of() : List.of(only)) : this.getSelectedReplays();

            Map<Replay, Form> before = new IdentityHashMap<>();

            for (Replay replay : targets)
            {
                ValueForm value = targetForm.apply(replay);
                Form current = value.get();

                /* Opening or closing the editor hands over the same form: setting it again would mark the film as changed */
                if (current != null && f != null && current.toData().equals(f.toData()))
                {
                    continue;
                }

                value.set(FormUtils.copy(f));

                if (edited && current != null)
                {
                    before.put(replay, current);
                }
            }

            /* Once all of them have the form they stay with, as one can point to another */
            if (this.panel.getData() != null)
            {
                before.forEach((replay, form) -> ReplayParts.follow(this.panel.getData(), replay, targetForm.apply(replay), form));
            }

            this.updateFilmEditor();

            if (onlyReplay != null)
            {
                this.syncStructureSnapshot();
            }

            if (consumer != null)
            {
                consumer.accept(f);
            }
            else if (this.formConsumer != null)
            {
                this.formConsumer.accept(f);
            }
        });

        if (palette != null)
        {
            palette.updatable();
            palette.onSave(this.panel::saveManually);
            palette.editor.onEdited = this.panel::markUnsavedChanges;

            Runnable onClose = null;

            if (filmId != null && !filmId.isEmpty() && lockReplayIndex >= 0)
            {
                CollabFilmClientNetwork.sendReplayFormLock(filmId, lockReplayIndex);
                onClose = () -> CollabFilmClientNetwork.sendReplayFormLock(filmId, -1);
            }

            if (onlyReplay != null)
            {
                /* A replay that was added and got no form is synced when the palette closes */
                Runnable release = onClose;

                onClose = () ->
                {
                    if (release != null)
                    {
                        release.run();
                    }

                    this.syncStructureSnapshot();
                };
            }

            if (onClose != null)
            {
                palette.onClose(onClose);
            }
        }

        return palette;
    }

    /** @return the replay now at the position the given one had in the film (the replays can be replaced by a sync), or the given one when it is still in the film */
    private Replay currentReplay(Replay replay, int index)
    {
        Film film = this.panel.getData();

        if (replay == null || film == null)
        {
            return replay;
        }

        List<Replay> replays = film.replays.getList();

        if (replays.contains(replay))
        {
            return replay;
        }

        return index >= 0 && index < replays.size() ? replays.get(index) : null;
    }

    public void syncStructureSnapshot()
    {
        Film film = this.panel.getData();

        if (CollabFilmClientNetwork.isConnected() && film != null && film.getId() != null && !film.getId().isEmpty())
        {
            CollabFilmClientNetwork.sendFilmStructureSnapshot(film.getId(), film);
        }
    }

    private boolean canEditStructure()
    {
        return BbsOpClientState.canEditPanel(this.panel) && !CoopSessionClient.isInSession();
    }

    public void addReplay()
    {
        if (!this.canEditStructure())
        {
            return;
        }

        this.actions.addReplay();
    }

    public Replay importForm(Form form, Vector3d position)
    {
        return this.canEditStructure() ? this.actions.importForm(form, position) : null;
    }

    public void addReplay(Vector3d position, float pitch, float yaw)
    {
        if (!this.canEditStructure())
        {
            return;
        }

        this.actions.addReplay(position, pitch, yaw);
    }

    void updateFilmEditor()
    {
        this.panel.getController().createEntities();
        this.panel.replayEditor.updateChannelsList();

        if (this.panel.povEditor != null)
        {
            this.panel.povEditor.updateChannelsList();
        }
    }

    public void dupeReplay()
    {
        if (!this.canEditStructure())
        {
            return;
        }

        this.actions.dupeReplay();
    }

    /** The name a group row shows. */
    static String groupName(Replay group)
    {
        String label = group.label.get();

        return label.isEmpty() ? UIKeys.SCENE_REPLAYS_GROUP_DEFAULT_NAME.get() : label;
    }

    void addGroup()
    {
        if (this.canEditStructure())
        {
            this.groups.addGroup();
        }
    }

    void renameGroup(Replay group)
    {
        if (this.canEditStructure())
        {
            this.groups.rename(group);
        }
    }

    void ungroup(Replay group)
    {
        if (this.canEditStructure())
        {
            this.groups.ungroup(group);
        }
    }

    void deleteGroup(Replay group)
    {
        if (this.canEditStructure())
        {
            this.groups.delete(group);
        }
    }

    void copyGroup(Replay group)
    {
        this.groups.copy(group);
    }

    void duplicateGroup(Replay group)
    {
        if (this.canEditStructure())
        {
            this.groups.duplicate(group);
        }
    }

    void pasteGroup(MapType data)
    {
        if (this.canEditStructure())
        {
            this.groups.paste(data);
        }
    }

    void leaveGroup()
    {
        if (this.canEditStructure())
        {
            this.groups.leave(this.getSelectedReplays());
        }
    }

    void openGroupColor(Replay group)
    {
        if (this.canEditStructure())
        {
            this.groups.openColorOverlay(group);
        }
    }

    void resetGroupColor(Replay group)
    {
        if (this.canEditStructure())
        {
            this.groups.resetColor(group);
        }
    }

    void selectGroupMembers(Replay group)
    {
        this.groups.selectMembers(group);
    }

    void toggleGroupEnabled(Replay group)
    {
        if (this.canEditStructure())
        {
            this.groups.toggleEnabled(group);
            this.refreshReplayList();
        }
    }

    boolean hasGroups()
    {
        return this.groups.hasGroups();
    }

    void openMoveToGroupContextMenu()
    {
        if (this.canEditStructure())
        {
            this.groups.openMoveToGroupContextMenu();
        }
    }

    /** Whether any selected replay is inside a group. */
    boolean selectionInGroup()
    {
        for (Replay replay : this.getSelectedReplays())
        {
            if (!replay.group.get().isEmpty())
            {
                return true;
            }
        }

        return false;
    }

    public void removeReplay()
    {
        if (!this.canEditStructure())
        {
            return;
        }

        this.actions.removeReplay();
    }

    @Override
    protected String elementToString(UIContext context, int i, ReplayListEntry element)
    {
        if (element.isGroup())
        {
            return groupName(element.replay);
        }

        int w = this.area.w - 20 - element.indent;

        return context.batcher.getFont().limitToWidth(element.replay.getName(), w);
    }

    @Override
    public int getHoveredIndex(UIContext context)
    {
        if (this.isFiltering() || !this.groupAnimator.isAnimating())
        {
            return super.getHoveredIndex(context);
        }

        return this.renderer.getReplayEntryIndexAt(context.mouseX, context.mouseY, false);
    }

    @Override
    public void render(UIContext context)
    {
        if (this.groupAnimator.updateAndCheckFinishedCollapse(this.collapsedGroups))
        {
            List<Replay> keep = new ArrayList<>(this.getSelectedReplays());

            this.refreshReplayList();
            this.restoreReplaySelection(keep);
        }

        if (!this.isFiltering() && this.groupAnimator.isAnimating())
        {
            this.scroll.scrollSize = this.renderer.computeAnimatedScrollSize();
            this.scroll.clamp();
        }

        super.render(context);
    }

    @Override
    public void renderList(UIContext context)
    {
        if (this.isFiltering() || !this.groupAnimator.isAnimating())
        {
            super.renderList(context);

            return;
        }

        this.renderer.renderAnimatedList(context);
    }

    @Override
    protected void renderElementPart(UIContext context, ReplayListEntry element, int i, int x, int y, boolean hover, boolean selected)
    {
        this.renderer.renderElementPart(context, element, i, x, y, hover, selected);
    }

    List<ReplayListEntry> getEntries()
    {
        return this.list;
    }

    boolean isDraggingEntry()
    {
        return this.isDragging();
    }

    boolean isFilteringEntries()
    {
        return this.isFiltering();
    }

    void renderEntry(UIContext context, ReplayListEntry element, int i, int x, int y, boolean hover, boolean selected)
    {
        this.renderListElement(context, element, i, x, y, hover, selected);
    }

    void renderSuperElementPart(UIContext context, ReplayListEntry element, int i, int x, int y, boolean hover, boolean selected)
    {
        super.renderElementPart(context, element, i, x, y, hover, selected);
    }

    String formatEntryLabel(UIContext context, int i, ReplayListEntry element)
    {
        return this.elementToString(context, i, element);
    }
}
