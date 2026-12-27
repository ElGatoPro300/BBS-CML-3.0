package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.commits.UIFilmCommitsView;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.modifiers.presets.ModifierFoldRoles;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.settings.values.ui.PanelPlacement;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dock.DockStackCollector;
import mchorse.bbs_mod.ui.film.views.FreeViews;
import mchorse.bbs_mod.ui.film.views.UIFreeCameraPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIDropdown;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.context.UISubmenuAction;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.presets.UICopyPasteController;
import mchorse.bbs_mod.utils.presets.PresetManager;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Film window commands and persistence; the shared dock owns all geometry. */
final class FilmLayoutController
{
    private static final String TOOLBAR_DOCKS = "timeline_toolbar_docks";
    /* The tracks that are folded, by role, so they come back folded in any film; a preset that has none leaves every fold as it is */
    private static final String TRACK_FOLDS = "track_folds";

    private final UIFilmPanel panel;
    private final ValueEditorLayout settings;
    private final UICopyPasteController presets;

    FilmLayoutController(UIFilmPanel panel)
    {
        this.panel = panel;
        this.settings = BBSSettings.editorLayoutSettings;
        FilmLayoutPresets.seed(PresetManager.LAYOUTS);
        this.presets = new UICopyPasteController(PresetManager.LAYOUTS, "_CopyFilmLayout")
            .supplier(this::presetData).consumer(this::applyPreset)
            .preview(FilmLayoutPresetTooltip::new);
    }

    boolean isLocked()
    {
        return !this.settings.isDockUnlocked(ValueEditorLayout.FILM);
    }

    /** Whether Actors and Properties share one panel, so Properties is not a dock panel of its own. */
    static boolean isReplayPropertiesMerged()
    {
        return BBSSettings.editorMergeReplayProperties != null && BBSSettings.editorMergeReplayProperties.get();
    }

    EditorLayoutNode ensurePanels(EditorLayoutNode root)
    {
        return this.ensure(root, this.settings.getHiddenPanels(ValueEditorLayout.FILM));
    }

    /**
     * Single entry for completing a film layout, whatever produced it (stored tree, preset, layout
     * undo, reset, panel menu). While merged, the spot Properties held is remembered before it is
     * stripped; once it is a dock panel again that spot is used and forgotten.
     */
    private EditorLayoutNode ensure(EditorLayoutNode root, Set<String> hidden)
    {
        boolean merged = FilmLayoutController.isReplayPropertiesMerged();
        PanelPlacement stored = this.settings.getPlacement(ValueEditorLayout.FILM, FilmDockRequiredPanels.REPLAY_PROPS);

        if (merged && root != null && DockStackCollector.panelIds(root).contains(FilmDockRequiredPanels.REPLAY_PROPS))
        {
            PanelPlacement current = PanelPlacement.describe(root, FilmDockRequiredPanels.REPLAY_PROPS);

            if (current != null && !current.equals(stored))
            {
                stored = current;
                this.settings.setPlacement(ValueEditorLayout.FILM, FilmDockRequiredPanels.REPLAY_PROPS, current);
            }
        }

        EditorLayoutNode out = FilmDockRequiredPanels.ensureForMode(root, hidden, merged, stored);

        if (!merged && stored != null && DockStackCollector.panelIds(out).contains(FilmDockRequiredPanels.REPLAY_PROPS))
        {
            this.settings.setPlacement(ValueEditorLayout.FILM, FilmDockRequiredPanels.REPLAY_PROPS, null);
        }

        return out;
    }

    /**
     * Brings the mounted panels in line with the merge setting, live. Runs after the setting has
     * changed and does nothing when they already match, so a burst of toggles is harmless.
     *
     * <p>Order matters: merging lets {@link #ensure} record where Properties sat <b>before</b> it
     * strips the leaf, and unmerging mounts the element first so the leaf it restores has a panel.
     * Hidden ids are never touched. No layout-undo step is pushed: the setting is not part of
     * the layout, so undoing to a tree from the other mode would only be normalized straight back.
     */
    void applyReplayPanelsMode(FilmWorkspace workspace)
    {
        boolean merged = FilmLayoutController.isReplayPropertiesMerged();

        if (workspace.isReplayPanelsMerged() == merged)
        {
            return;
        }

        Set<String> hidden = this.settings.getHiddenPanels(ValueEditorLayout.FILM);

        this.panel.dock.clearPanelDragState();

        if (merged)
        {
            this.settings.setFilmLayoutRoot(this.ensure(this.settings.getFilmLayoutRoot(), hidden));
            workspace.mergeReplayPanels();
            this.panel.dock.getDragController().unregisterPanel(FilmDockRequiredPanels.REPLAY_PROPS);
        }
        else
        {
            workspace.splitReplayPanels();
            this.panel.dock.getDragController().registerPanel(FilmDockRequiredPanels.REPLAY_PROPS);
            this.settings.setFilmLayoutRoot(this.ensure(this.settings.getFilmLayoutRoot(), hidden));
        }

        this.refresh();
    }

    /** Panels the film dock can show: everything mounted, minus Properties while it lives inside Actors. */
    private Set<String> availablePanelIds()
    {
        Set<String> ids = new LinkedHashSet<>(this.panel.getDockPanels().keySet());

        if (FilmLayoutController.isReplayPropertiesMerged())
        {
            ids.remove(FilmDockRequiredPanels.REPLAY_PROPS);
        }

        return ids;
    }

    void fillPanelsMenu(ContextMenuManager menu)
    {
        Set<String> present = DockStackCollector.panelIds(this.settings.getFilmLayoutRoot());

        for (String id : this.availablePanelIds())
        {
            boolean visible = present.contains(id);

            menu.action(visible ? Icons.CHECKMARK : Icons.NONE, this.panel.getDockPanelLabel(id), () -> this.setVisible(id, !visible));
        }
    }

    void fillDockPanelMenu(ContextMenuManager menu, String id)
    {
        UIContext context = this.panel.getContext();

        if (context == null || !this.panel.isDockLayoutInteractionEnabled())
        {
            return;
        }

        Set<String> available = this.availablePanelIds();
        Set<String> present = new HashSet<>(DockStackCollector.panelIds(this.settings.getFilmLayoutRoot()));
        present.retainAll(available);

        if (present.contains(id) && present.size() > 1)
        {
            menu.action(Icons.REMOVE, UIKeys.GENERAL_REMOVE, () -> this.setVisible(id, false));
        }

        available.removeAll(present);

        if (!available.isEmpty())
        {
            UIDropdown.UIDropdownList list = new UIDropdown.UIDropdownList(new Area(context.mouseX, context.mouseY, 0, 0), true);
            menu.custom(list);
            menu.action(new UISubmenuAction(list, Icons.ADD, UIKeys.GENERAL_ADD, submenu ->
            {
                for (String missing : available)
                {
                    submenu.action(this.panel.getDockPanelIcon(missing), this.panel.getDockPanelLabel(missing),
                        () -> this.setVisible(missing, true));
                }
            }));
        }
    }

    void fillLayoutMenu(ContextMenuManager menu)
    {
        menu.action(this.isLocked() ? Icons.LOCKED : Icons.UNLOCKED,
            this.isLocked() ? UIKeys.FILM_LAYOUT_UNLOCK : UIKeys.FILM_LAYOUT_LOCK, this::toggleLock);
        menu.action(Icons.LAYOUT, UIKeys.FILM_LAYOUT_PRESETS, () ->
        {
            UIContext context = this.panel.getContext();

            this.presets.openPresets(context, context.mouseX, context.mouseY);
        });
        menu.action(Icons.REFRESH, UIKeys.FILM_LAYOUT_RESET, this::reset);
    }

    private void setVisible(String id, boolean visible)
    {
        if (id.startsWith(FilmVideoWindows.PREFIX))
        {
            this.panel.hideVideoReference(id);
            return;
        }
        EditorLayoutNode root = this.settings.getFilmLayoutRoot();
        Set<String> present = DockStackCollector.panelIds(root);
        Set<String> hidden = this.settings.getHiddenPanels(ValueEditorLayout.FILM);

        present.retainAll(this.availablePanelIds());

        if (!visible && present.size() <= 1)
        {
            return;
        }

        this.panel.dock.pushLayoutUndoSnapshot();

        if (visible)
        {
            hidden.remove(id);

            if (FreeViews.isView(id) || UIFilmCommitsView.ID.equals(id))
            {
                PanelPlacement placement = this.settings.getPlacement(ValueEditorLayout.FILM, id);

                if (placement == null)
                {
                    placement = FreeViews.isView(id)
                        ? new PanelPlacement(List.of("preview"), EditorLayoutNode.EDGE_RIGHT, 0.5F, false)
                        : new PanelPlacement(List.of("editArea"), -1, 0.5F, false);
                }

                String anchor = FreeViews.isView(id) ? "preview" : "editArea";

                root = PanelPlacement.apply(root, id, placement, anchor);
            }
        }
        else
        {
            if (FreeViews.isView(id) || UIFilmCommitsView.ID.equals(id))
            {
                this.settings.setPlacement(ValueEditorLayout.FILM, id, PanelPlacement.describe(root, id));

                if (this.panel.getDockPanels().get(id) instanceof UIFreeCameraPanel view)
                {
                    view.setActive(false);
                }
            }

            hidden.add(id);
            root = EditorLayoutNode.copyWithRemovedPanel(root, id);
        }

        this.settings.setHiddenPanels(ValueEditorLayout.FILM, hidden);
        this.settings.setFilmLayoutRoot(this.ensure(root, hidden));
        this.refresh();

        if (visible)
        {
            this.panel.dock.activateDockStackTab(id, id);
        }
    }

    private void toggleLock()
    {
        this.settings.setDockUnlocked(ValueEditorLayout.FILM, this.isLocked());
        this.refresh();
    }

    private void reset()
    {
        this.panel.dock.pushLayoutUndoSnapshot();
        this.settings.setHiddenPanels(ValueEditorLayout.FILM, Set.of());
        this.settings.setFilmLayoutRoot(EditorLayoutNode.defaultFilmLayout());
        BBSSettings.timelineToolbarDocks.reset();
        this.refresh();
    }

    private void refresh()
    {
        this.panel.dock.clearPanelDragState();
        this.panel.dock.setup(false);
        this.panel.requestDockResize();
    }

    /** The roles of the tracks that are folded now: the modifiers of the film and the groups of tracks of the replay editor. Only the folded ones. */
    private MapType trackFoldsData(Film film)
    {
        MapType folds = new MapType();
        MapType modifiers = new MapType();
        MapType groups = new MapType();

        for (Map.Entry<String, Boolean> entry : ModifierFoldRoles.capture(this.settings, ModifierFoldRoles.typesOf(film)).entrySet())
        {
            if (entry.getValue())
            {
                modifiers.putBool(entry.getKey(), true);
            }
        }

        for (Map.Entry<String, Boolean> entry : this.panel.replayEditor.portableTrackGroupFolds().entrySet())
        {
            groups.putBool(entry.getKey(), true);
        }

        if (!modifiers.isEmpty())
        {
            folds.put("modifiers", modifiers);
        }

        if (!groups.isEmpty())
        {
            folds.put("groups", groups);
        }

        return folds;
    }

    /** Makes the folded roles of a preset the default of the tracks, over what was folded by hand; what is folded after wins over it. */
    private void applyTrackFolds(MapType folds)
    {
        Map<String, Boolean> modifiers = new HashMap<>();
        Map<String, Boolean> groups = new HashMap<>();

        for (String key : folds.getMap("modifiers").keys())
        {
            modifiers.put(key, folds.getMap("modifiers").getBool(key));
        }

        for (String key : folds.getMap("groups").keys())
        {
            groups.put(key, folds.getMap("groups").getBool(key));
        }

        ModifierFoldRoles.apply(this.settings, ModifierFoldRoles.typesOf(this.panel.getData()), modifiers, groups);
        this.panel.replayEditor.applyTrackGroupFolds(groups);
    }

    private MapType presetData()
    {
        MapType data = new MapType();
        ListType hidden = new ListType();

        for (String id : this.settings.getHiddenPanels(ValueEditorLayout.FILM))
        {
            hidden.add(new StringType(id));
        }

        data.put("film_layout", this.settings.getFilmLayoutRoot().toData());
        data.put("hidden_panels", hidden);
        data.put(TOOLBAR_DOCKS, BBSSettings.timelineToolbarDocks.toData());
        Film film = this.panel.getData();
        if (film != null)
        {
            MapType size = new MapType();
            size.putInt("width", FilmPreviewSizing.width(film));
            size.putInt("height", FilmPreviewSizing.height(film));
            data.put("resolution", size);
        }

        MapType folds = this.trackFoldsData(film);

        if (!folds.isEmpty())
        {
            data.put(TRACK_FOLDS, folds);
        }

        return data;
    }

    private void applyPreset(MapType data, int mouseX, int mouseY)
    {
        EditorLayoutNode root = EditorLayoutNode.fromData(data.get("film_layout"));

        if (root == null)
        {
            return;
        }

        Set<String> hidden = new HashSet<>();

        for (BaseType entry : data.getList("hidden_panels"))
        {
            if (entry.isString() && this.panel.getDockPanels().containsKey(entry.asString()))
            {
                hidden.add(entry.asString());
            }
        }

        if (hidden.containsAll(this.availablePanelIds()))
        {
            hidden.remove("preview");
        }

        this.panel.dock.pushLayoutUndoSnapshot();
        this.settings.setHiddenPanels(ValueEditorLayout.FILM, hidden);
        this.settings.setFilmLayoutRoot(this.ensure(root, hidden));

        /* Presets saved before the toolbars leave them where they are */
        if (data.has(TOOLBAR_DOCKS))
        {
            BBSSettings.timelineToolbarDocks.apply(data.get(TOOLBAR_DOCKS));
        }

        if (data.has(TRACK_FOLDS, BaseType.TYPE_MAP))
        {
            this.applyTrackFolds(data.getMap(TRACK_FOLDS));
        }

        Film film = this.panel.getData();
        if (film != null && data.has("resolution", BaseType.TYPE_MAP))
        {
            MapType size = data.getMap("resolution");
            if (size.getInt("width") >= 2 && size.getInt("height") >= 2)
            {
                BaseValue.edit(film.resolution, value -> value.set(size.getInt("width"), size.getInt("height")));
            }
        }
        this.refresh();
    }
}
