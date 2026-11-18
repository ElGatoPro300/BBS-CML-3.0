package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.collab.coop.CoopSessionClient;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.collab.presence.CollabPresenceClient;
import mchorse.bbs_mod.collab.presence.CollabTimelineCursorRenderer;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.Replays;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.core.ValueForm;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.pov.PovHandFormEditor;
import mchorse.bbs_mod.ui.film.pov.PovHeldItemEditor;
import mchorse.bbs_mod.ui.film.replays.process.ProcessReplaysHost;
import mchorse.bbs_mod.ui.film.replays.process.UIProcessReplaysPanel;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UINumberOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * This GUI is responsible for drawing replays available in the director thing
 */
public class UIReplayList extends UIList<ReplayListEntry>
{
    public UIFilmPanel panel;
    private final Consumer<Form> formConsumer;
    private final ReplayListActions actions;
    private final ReplayCategoryController categories;

    /** Category names whose replay rows are hidden (headers stay visible). */
    private final Set<String> collapsedCategories = new HashSet<>();

    /** Set while building the context menu when the cursor is on a category folder row. */
    private String contextFolderCategoryName;

    public UIReplayList(Consumer<List<Replay>> callback, Consumer<Form> formConsumer, UIFilmPanel panel)
    {
        super((entries) -> callback.accept(replaysFromEntries(entries)));

        this.formConsumer = formConsumer;
        this.panel = panel;

        ReplayListActionsHost host = this.createActionsHost();

        this.actions = new ReplayListActions(host);
        this.categories = new ReplayCategoryController(host);

        this.multi().sorting();
        this.context((menu) ->
        {
            Film film = this.panel.getData();

            menu.action(Icons.ADD, UIKeys.SCENE_REPLAYS_CONTEXT_ADD, this::addReplay);

            if (film != null)
            {
                menu.action(Icons.FOLDER, UIKeys.SCENE_REPLAYS_CONTEXT_ADD_CATEGORY, this.categories::openAddCategoryOverlay);
            }

            if (film != null && this.contextFolderCategoryName != null)
            {
                String cat = this.contextFolderCategoryName;

                menu.action(Icons.COLOR, UIKeys.SCENE_REPLAYS_CONTEXT_CATEGORY_COLOR, () -> this.categories.openColorOverlay(cat));

                if (this.categories.hasCustomColor(film, cat))
                {
                    menu.action(Icons.REFRESH, UIKeys.SCENE_REPLAYS_CONTEXT_RESET_CATEGORY_COLOR, () -> this.categories.resetColor(cat));
                }

                menu.action(Icons.TRASH, UIKeys.SCENE_REPLAYS_CONTEXT_REMOVE_CATEGORY, () -> this.categories.removeCategory(cat));
            }

            if (this.hasReplaySelection())
            {
                menu.action(Icons.COPY, UIKeys.SCENE_REPLAYS_CONTEXT_COPY, this::copyReplay);
            }

            MapType copyReplay = Window.getClipboardMap("_CopyReplay");

            if (copyReplay != null)
            {
                menu.action(Icons.PASTE, UIKeys.SCENE_REPLAYS_CONTEXT_PASTE, () -> this.pasteReplay(copyReplay));
            }

            if (film != null)
            {
                int duration = film.camera.calculateDuration();

                if (duration > 0)
                {
                    menu.action(Icons.PLAY, UIKeys.SCENE_REPLAYS_CONTEXT_FROM_CAMERA, () -> this.actions.fromCamera(duration));
                }
            }

            menu.action(Icons.BLOCK, UIKeys.SCENE_REPLAYS_CONTEXT_FROM_MODEL_BLOCK, this.actions::fromModelBlock);

            if (this.hasReplaySelection())
            {
                boolean shift = Window.isShiftPressed();
                MapType data = Window.getClipboardMap("_CopyKeyframes");

                if (film != null && this.categories.hasCategoryNames())
                {
                    menu.action(Icons.SHIFT_TO, UIKeys.SCENE_REPLAYS_CONTEXT_MOVE_TO_CATEGORY, this.categories::openMoveToCategoryContextMenu);
                }

                menu.action(Icons.ALL_DIRECTIONS, UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS, this::processReplays);
                menu.action(Icons.TIME, UIKeys.SCENE_REPLAYS_CONTEXT_OFFSET_TIME, this.actions::offsetTimeReplays);

                if (this.getSelectedReplays().size() > 1)
                {
                    menu.action(Icons.MATERIAL, UIKeys.SCENE_REPLAYS_CONTEXT_RANDOM_TEXTURES, this.actions::openRandomTexturesOverlay);
                }

                if (data != null)
                {
                    menu.action(Icons.PASTE, UIKeys.SCENE_REPLAYS_CONTEXT_PASTE_KEYFRAMES, () -> this.actions.pasteToReplays(data));
                }

                menu.action(Icons.DUPE, UIKeys.SCENE_REPLAYS_CONTEXT_DUPE, () ->
                {
                    if (Window.isShiftPressed() || shift)
                    {
                        this.dupeReplay();
                    }
                    else
                    {
                        UINumberOverlayPanel numberPanel = new UINumberOverlayPanel(UIKeys.SCENE_REPLAYS_CONTEXT_DUPE, UIKeys.SCENE_REPLAYS_CONTEXT_DUPE_DESCRIPTION, (n) ->
                        {
                            for (int i = 0; i < n; i++)
                            {
                                this.dupeReplay();
                            }
                        });

                        numberPanel.value.limit(1).integer();
                        numberPanel.value.setValue(1D);

                        UIOverlay.addOverlay(this.getContext(), numberPanel);
                    }
                });
                menu.action(Icons.REMOVE, UIKeys.SCENE_REPLAYS_CONTEXT_REMOVE, this::removeReplay);
            }
        });

        this.keys().register(Keys.DELETE, this::removeReplay)
            .inside()
            .label(UIKeys.SCENE_REPLAYS_CONTEXT_REMOVE)
            .active(this::hasReplaySelection)
            .category(UIKeys.FILM_REPLAY_TITLE);
        this.keys().register(Keys.COPY, this::copyReplay)
            .inside()
            .label(UIKeys.SCENE_REPLAYS_CONTEXT_COPY)
            .active(this::hasReplaySelection)
            .category(UIKeys.FILM_REPLAY_TITLE);
        this.keys().register(Keys.CUT, this::cutReplay)
            .inside()
            .active(this::hasReplaySelection)
            .category(UIKeys.FILM_REPLAY_TITLE);
        this.keys().register(Keys.PASTE, () ->
        {
            MapType data = Window.getClipboardMap("_CopyReplay");
            if (data != null)
            {
                this.pasteReplay(data);
            }
        }).inside()
            .label(UIKeys.SCENE_REPLAYS_CONTEXT_PASTE)
            .active(() -> Window.getClipboardMap("_CopyReplay") != null && this.panel != null && this.panel.getData() != null)
            .category(UIKeys.FILM_REPLAY_TITLE);
        this.keys().register(Keys.REPLAYS_DUPE, this::dupeReplay)
            .inside()
            .label(UIKeys.SCENE_REPLAYS_CONTEXT_DUPE)
            .active(this::hasReplaySelection)
            .category(UIKeys.FILM_REPLAY_TITLE);
        this.keys().register(Keys.REPLAYS_SELECT_ALL, this::selectAllReplays)
            .inside()
            .category(UIKeys.FILM_REPLAY_TITLE);
        this.keys().register(Keys.FORMS_EDIT, () ->
        {
            Replay r = this.getSelectedReplayFirst();
            if (r != null)
            {
                this.openFormEditor(r.form, true, null);
            }
        }).inside()
            .category(UIKeys.FILM_REPLAY_TITLE);
    }

    private void selectAllReplays()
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
        this.contextFolderCategoryName = null;

        int idx = this.getIndexAtCursor(context);

        if (this.exists(idx))
        {
            ReplayListEntry e = this.list.get(idx);

            if (e.isFolder())
            {
                String cat = Replay.normalizeCategory(e.folderName);

                if (!cat.isEmpty())
                {
                    this.contextFolderCategoryName = cat;
                }
            }
        }

        try
        {
            return super.createContextMenu(context);
        }
        finally
        {
            this.contextFolderCategoryName = null;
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
     * Ensure the replay row is visible and selected (expands its category if needed).
     */
    public void scrollToReplay(Replay replay)
    {
        if (replay == null)
        {
            return;
        }

        String cat = Replay.normalizeCategory(replay.category.get());

        if (!cat.isEmpty())
        {
            this.collapsedCategories.remove(cat);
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

    private void restoreReplaySelection(List<Replay> replays)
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
    private List<Replay> getSelectedReplaysInViewOrder()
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
    private int getVisibleReplayIndex(Replay replay)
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

        TreeSet<String> categories = this.categories.collectCategoryNames(film);

        this.collapsedCategories.removeIf((name) -> !categories.contains(name));

        List<Replay> all = film.replays.getList();
        List<ReplayListEntry> entries = new ArrayList<>();
        int indent = 12;

        for (String c : categories)
        {
            List<Replay> children = new ArrayList<>();

            for (Replay r : all)
            {
                if (c.equals(Replay.normalizeCategory(r.category.get())))
                {
                    children.add(r);
                }
            }

            entries.add(ReplayListEntry.folder(c, children.size()));

            if (!this.collapsedCategories.contains(c))
            {
                for (Replay r : children)
                {
                    entries.add(ReplayListEntry.replay(r, indent, c));
                }
            }
        }

        for (Replay r : all)
        {
            if (Replay.normalizeCategory(r.category.get()).isEmpty())
            {
                entries.add(ReplayListEntry.replay(r));
            }
        }

        this.setList(entries);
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
            int index = this.scroll.getIndex(context.mouseX, context.mouseY);

            if (this.exists(index))
            {
                ReplayListEntry entry = this.list.get(index);

                if (entry.isFolder())
                {
                    String name = Replay.normalizeCategory(entry.folderName);

                    if (this.collapsedCategories.contains(name))
                    {
                        this.collapsedCategories.remove(name);
                    }
                    else
                    {
                        this.collapsedCategories.add(name);
                    }

                    List<Replay> keep = new ArrayList<>(this.getSelectedReplays());
                    this.refreshReplayList();
                    this.restoreReplaySelection(keep);
                    this.update();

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
                int index = this.scroll.getIndex(context.mouseX, context.mouseY);

                /* Past the last row (empty padding below short lists): move to root — no root replay row to drop on. */
                if (index == -2)
                {
                    ReplayListEntry dragged = this.list.get(this.dragging);

                    if (dragged.isReplay())
                    {
                        this.categories.applyCategory(List.of(dragged.replay), "");
                    }
                }
                else if (index != this.dragging && this.exists(index))
                {
                    ReplayListEntry a = this.list.get(this.dragging);
                    ReplayListEntry b = this.list.get(index);

                    if (a.isReplay() && b.isFolder())
                    {
                        this.categories.dropOntoCategory(b, a);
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

        this.categories.assignCategoryValue(ef.replay, et.replay.category.get());

        int globalFrom = all.indexOf(ef.replay);
        int globalTo = all.indexOf(et.replay);

        if (globalFrom < 0 || globalTo < 0)
        {
            return;
        }

        Replay value = all.get(globalFrom);

        data.preNotify(IValueListener.FLAG_UNMERGEABLE);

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

    private void processReplays()
    {
        Replay first = this.getSelectedReplayFirst();

        if (first == null)
        {
            return;
        }

        UIProcessReplaysPanel panel = new UIProcessReplaysPanel(first, this.createProcessHost());

        UIOverlay.addOverlay(this.getContext(), panel, 320, 320);
    }

    private ProcessReplaysHost createProcessHost()
    {
        return new ProcessReplaysHost()
        {
            @Override
            public UIContext getContext()
            {
                return UIReplayList.this.getContext();
            }

            @Override
            public Film getFilm()
            {
                return UIReplayList.this.panel.getData();
            }

            @Override
            public List<Replay> getSelectedReplaysInViewOrder()
            {
                return UIReplayList.this.getSelectedReplaysInViewOrder();
            }

            @Override
            public int getVisibleReplayIndex(Replay replay)
            {
                return UIReplayList.this.getVisibleReplayIndex(replay);
            }

            @Override
            public void afterProcessApplied()
            {
                UIReplayList.this.updateFilmEditor();
            }
        };
    }

    private ReplayListActionsHost createActionsHost()
    {
        return new ReplayListActionsHost()
        {
            @Override
            public UIContext getContext()
            {
                return UIReplayList.this.getContext();
            }

            @Override
            public UIFilmPanel getPanel()
            {
                return UIReplayList.this.panel;
            }

            @Override
            public Film getFilm()
            {
                return UIReplayList.this.panel.getData();
            }

            @Override
            public Camera getCamera()
            {
                return UIReplayList.this.panel.getCamera();
            }

            @Override
            public int getCursor()
            {
                return UIReplayList.this.panel.getCursor();
            }

            @Override
            public List<Replay> getSelectedReplays()
            {
                return UIReplayList.this.getSelectedReplays();
            }

            @Override
            public List<Replay> getSelectedReplaysInViewOrder()
            {
                return UIReplayList.this.getSelectedReplaysInViewOrder();
            }

            @Override
            public Replay getSelectedReplayFirst()
            {
                return UIReplayList.this.getSelectedReplayFirst();
            }

            @Override
            public boolean hasReplaySelection()
            {
                return UIReplayList.this.hasReplaySelection();
            }

            @Override
            public int getVisibleReplayIndex(Replay replay)
            {
                return UIReplayList.this.getVisibleReplayIndex(replay);
            }

            @Override
            public void refreshReplayList()
            {
                UIReplayList.this.refreshReplayList();
            }

            @Override
            public void restoreReplaySelection(List<Replay> replays)
            {
                UIReplayList.this.restoreReplaySelection(replays);
            }

            @Override
            public void scrollToReplay(Replay replay)
            {
                UIReplayList.this.scrollToReplay(replay);
            }

            @Override
            public void updateList()
            {
                UIReplayList.this.update();
            }

            @Override
            public void updateFilmEditor()
            {
                UIReplayList.this.updateFilmEditor();
            }

            @Override
            public void syncStructureSnapshot()
            {
                UIReplayList.this.syncStructureSnapshot();
            }

            @Override
            public void setActiveReplay(Replay replay)
            {
                UIReplayList.this.panel.replayEditor.setReplay(replay);
            }

            @Override
            public void openFormEditor(ValueForm form, boolean editing, Consumer<Form> consumer)
            {
                UIReplayList.this.openFormEditor(form, editing, consumer);
            }

            @Override
            public Set<String> collapsedCategories()
            {
                return UIReplayList.this.collapsedCategories;
            }
        };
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
        this.openFormEditor(form.get(), editing, consumer, targetForm);
    }

    public void openPovHandEditor(Replay replay, boolean editing, Consumer<Form> consumer)
    {
        Form initial = replay.pov.hand.baseForm.get();
        UIFormPalette palette = this.openFormEditor(initial == null ? replay.form.get() : initial, editing, consumer,
            selected -> selected.pov.hand.baseForm);
        if (palette != null) PovHandFormEditor.configure(palette, hand ->
            PovHeldItemEditor.open(this.getParentContainer(), this.panel, replay,
                new ArrayList<>(this.getSelectedReplays()), hand, this::updateFilmEditor));
    }

    private UIFormPalette openFormEditor(Form initial, boolean editing, Consumer<Form> consumer, Function<Replay, ValueForm> targetForm)
    {
        if (!BbsOpClientState.canEditPanel(this.panel))
        {
            return null;
        }

        Film film = this.panel.getData();
        String filmId = film == null ? null : film.getId();
        Replay activeReplay = this.panel.replayEditor.getReplay();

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

        UIFormPalette palette = UIFormPalette.open(target, editing, initial, (f) ->
        {
            for (Replay replay : this.getSelectedReplays())
            {
                targetForm.apply(replay).set(FormUtils.copy(f));
            }

            this.updateFilmEditor();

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

            if (filmId != null && !filmId.isEmpty() && lockReplayIndex >= 0)
            {
                CollabFilmClientNetwork.sendReplayFormLock(filmId, lockReplayIndex);
                palette.onClose(() -> CollabFilmClientNetwork.sendReplayFormLock(filmId, -1));
            }
        }

        return palette;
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

    public void addReplay(Vector3d position, float pitch, float yaw)
    {
        if (!this.canEditStructure())
        {
            return;
        }

        this.actions.addReplay(position, pitch, yaw);
    }

    private void updateFilmEditor()
    {
        this.panel.getController().createEntities();
        this.panel.replayEditor.updateChannelsList();
    }

    public void dupeReplay()
    {
        if (!this.canEditStructure())
        {
            return;
        }

        this.actions.dupeReplay();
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
        if (element.isFolder())
        {
            return element.folderName;
        }

        int w = this.area.w - 20 - element.indent;

        return context.batcher.getFont().limitToWidth(element.replay.getName(), w);
    }

    private void renderFolderRow(UIContext context, ReplayListEntry element, int x, int y, boolean hover)
    {
        Film film = this.panel.getData();
        String normalized = Replay.normalizeCategory(element.folderName);
        boolean collapsed = this.collapsedCategories.contains(normalized);
        int accent = this.categories.getColor(film, normalized);
        int scrollbarW = this.scroll.hasScrollbar() ? this.scroll.getScrollbarWidth() : 0;
        int w = this.area.w - scrollbarW;
        int h = this.scroll.scrollItemSize;
        boolean dropTarget = hover && this.isDragging() && this.exists(this.dragging) && this.list.get(this.dragging).isReplay();
        boolean highlight = hover || dropTarget;

        context.batcher.box(x, y, x + w, y + h, highlight ? 0x36000000 : 0x24000000);
        context.batcher.gradientHBox(x, y, x + w, y + h,
            Colors.setA(accent, highlight ? 0.34F : 0.16F),
            Colors.setA(accent, highlight ? 0.10F : 0.03F));
        context.batcher.box(x, y + h - 1, x + w, y + h, 0x18FFFFFF);
        context.batcher.box(x, y, x + 2, y + h, accent | Colors.A100);

        if (dropTarget)
        {
            context.batcher.outline(x, y, x + w, y + h, accent | Colors.A100);
        }

        Icon chevron = collapsed ? Icons.HORIZONTAL_ARROW : Icons.VERTICAL_ARROW;
        int chevronX = x + w - chevron.w;
        int chevronY = y + (h - chevron.h) / 2;

        context.batcher.icon(chevron, highlight ? Colors.WHITE : 0xFFD0D0D0, chevronX, chevronY);

        FontRenderer font = context.batcher.getFont();
        String countText = String.valueOf(element.count);
        int countW = font.getWidth(countText);
        int countX = chevronX - countW - 2;
        int textY = y + (h - font.getHeight()) / 2;

        context.batcher.textShadow(countText, countX, textY, Colors.setA(Colors.WHITE, highlight ? 0.85F : 0.50F));

        int labelX = x + 7;
        String label = font.limitToWidth(element.folderName, Math.max(8, countX - labelX - 6));

        context.batcher.textShadow(label, labelX, textY, highlight ? Colors.WHITE : 0xFFE6E6E6);
    }

    @Override
    protected void renderElementPart(UIContext context, ReplayListEntry element, int i, int x, int y, boolean hover, boolean selected)
    {
        if (element.isFolder())
        {
            this.renderFolderRow(context, element, x, y, hover);

            return;
        }

        if (element.indent > 0 && !element.categoryName.isEmpty())
        {
            int guideColor = Colors.setA(this.categories.getColor(this.panel.getData(), element.categoryName), 0.35F);

            context.batcher.box(x + 5, y, x + 6, y + this.scroll.scrollItemSize, guideColor);
        }

        x += element.indent;

        Replay replay = element.replay;

        if (replay.enabled.get())
        {
            super.renderElementPart(context, element, i, x, y, hover, selected);
        }
        else
        {
            context.batcher.textShadow(this.elementToString(context, i, element), x + 4, y + (this.scroll.scrollItemSize - context.batcher.getFont().getHeight()) / 2, hover ? Colors.mulRGB(Colors.HIGHLIGHT, 0.75F) : Colors.GRAY);
        }

        Form form = replay.form.get();

        if (form != null)
        {
            int formX = this.area.x + this.area.w - 30;

            context.batcher.clip(formX, y, 40, 20, context);

            int formY = y - 10;

            FormUtilsClient.renderUI(form, context, formX, formY, formX + 40, formY + 40);

            context.batcher.unclip(context);

            if (replay.fp.get())
            {
                context.batcher.outlinedIcon(Icons.ARROW_UP, formX, formY + 20, 0.5F, 0.5F);
            }
        }

        Film film = this.panel.getData();

        if (film != null && film.getId() != null)
        {
            int globalIndex = film.replays.getList().indexOf(replay);

            CollabTimelineCursorRenderer.renderReplayRowPresence(context, film.getId(), globalIndex, this.area.ex(), y, this.scroll.scrollItemSize);
        }
    }
}
