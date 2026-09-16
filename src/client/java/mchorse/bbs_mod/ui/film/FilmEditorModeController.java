package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanels;
import mchorse.bbs_mod.ui.dock.FilmDockLayout;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.presets.UICopyPasteController;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.presets.PresetManager;

import java.util.ArrayList;
import java.util.List;

/**
 * Film sidebar chrome: editor-mode switching (camera / replay / action), timeline X
 * viewport restore, layout lock/presets icons, and the options gear (menu body stays on
 * the panel host).
 */
public class FilmEditorModeController
{
    public interface Host
    {
        UIClipsPanel cameraEditor();

        UIReplaysEditor replayEditor();

        UIClipsPanel actionEditor();

        FilmDockLayout dock();

        boolean hasFilmInCurrentTab();

        boolean isMainPanelActive();

        boolean isEditAreaPanelActive();

        /** Preview sizing + flight side-effects after a mode switch. */
        void afterEditorModeChanged();

        /** Opens the film options context menu (body owned by {@link UIFilmPanel}). */
        void openFilmOptionsMenu();

        void refreshEditPanelOffsets();
    }

    public final UIIcon openFilmMenu;
    public final UIIcon openCameraEditor;
    public final UIIcon openReplayEditor;
    public final UIIcon openActionEditor;
    public final UIIcon lockLayoutButton;
    public final UIIcon layoutPresetsButton;

    private final Host host;
    private final List<UIElement> panels = new ArrayList<>();
    private final UICopyPasteController layoutPresetsController;

    private UIElement selectedMainEditorPanel;
    private boolean layoutLocked = true;
    private double timelineXMin = Double.NaN;
    private double timelineXMax = Double.NaN;

    public FilmEditorModeController(Host host)
    {
        this.host = host;

        UIClipsPanel cameraEditor = host.cameraEditor();
        UIReplaysEditor replayEditor = host.replayEditor();
        UIClipsPanel actionEditor = host.actionEditor();

        this.panels.add(cameraEditor);
        this.panels.add(replayEditor);
        this.panels.add(actionEditor);
        this.selectedMainEditorPanel = cameraEditor;

        this.openFilmMenu = new UIIcon(Icons.GEAR, (b) -> this.host.openFilmOptionsMenu());
        this.openFilmMenu.tooltip(UIKeys.FILM_OPTIONS, Direction.LEFT);

        this.openCameraEditor = new UIIcon(Icons.FRUSTUM, (b) -> this.showPanel(cameraEditor));
        this.openCameraEditor.tooltip(UIKeys.FILM_OPEN_CAMERA_EDITOR, Direction.LEFT);

        this.openReplayEditor = new UIIcon(Icons.SCENE, (b) -> this.showPanel(replayEditor));
        this.openReplayEditor.tooltip(UIKeys.FILM_OPEN_REPLAY_EDITOR, Direction.LEFT);

        this.openActionEditor = new UIIcon(Icons.ACTION, (b) -> this.showPanel(actionEditor));
        this.openActionEditor.tooltip(UIKeys.FILM_OPEN_ACTION_EDITOR, Direction.LEFT);

        this.lockLayoutButton = new UIIcon(() -> this.layoutLocked ? Icons.LOCKED : Icons.UNLOCKED, (b) -> this.toggleLayoutLock());
        this.updateLockButtonTooltip();

        this.layoutPresetsController = new UICopyPasteController(PresetManager.LAYOUTS, "_CopyFilmLayout")
            .supplier(this::getFilmLayoutPresetData)
            .consumer(this::applyFilmLayoutFromPreset);

        this.layoutPresetsButton = new UIIcon(Icons.LAYOUT, (b) ->
        {
            UIContext ctx = b.getContext();

            this.layoutPresetsController.openPresets(ctx, ctx.mouseX, ctx.mouseY);
        });
        this.layoutPresetsButton.context((menu) -> menu.action(Icons.REFRESH, UIKeys.FILM_LAYOUT_RESET, this::resetFilmLayout));
        this.layoutPresetsButton.tooltip(UIKeys.FILM_LAYOUT_PRESETS, Direction.LEFT);
    }

    /**
     * Mounts mode icons on the sidebar bar and lock/presets on the panel root.
     */
    public void attach(UIElement iconBar, UIElement panelRoot)
    {
        int offset = UIFilmPanel.EDIT_PANEL_TOP_OFFSET_PX;

        this.lockLayoutButton.relative(iconBar).x(0).y(1F, -offset).w(offset).h(offset);
        this.layoutPresetsButton.relative(iconBar).x(0).y(1F, -offset * 2).w(offset).h(offset);

        iconBar.add(this.openFilmMenu, this.openCameraEditor.marginTop(9), this.openReplayEditor, this.openActionEditor);
        panelRoot.add(this.lockLayoutButton);
        panelRoot.add(this.layoutPresetsButton);
    }

    public void registerCycleKeybind(UIElement keyOwner, IKey category)
    {
        keyOwner.keys().register(Keys.FILM_CONTROLLER_CYCLE_EDITORS, () ->
        {
            this.cycleEditors();
            UIUtils.playClick();
        }).category(category);
    }

    public void cycleEditors()
    {
        int next = MathUtils.cycler(this.getPanelIndex() + (Window.isShiftPressed() ? -1 : 1), this.panels);

        this.showPanel(next);
    }

    public boolean isLayoutLocked()
    {
        return this.layoutLocked;
    }

    public int getEditPanelTopOffsetPx()
    {
        return this.layoutLocked ? 0 : UIFilmPanel.EDIT_PANEL_TOP_OFFSET_PX;
    }

    public void setModeIconsEnabled(boolean enabled)
    {
        this.openFilmMenu.setEnabled(enabled);
        this.openCameraEditor.setEnabled(enabled);
        this.openReplayEditor.setEnabled(enabled);
        this.openActionEditor.setEnabled(enabled);
    }

    public void renderModeHighlights(Batcher2D batcher)
    {
        if (this.host.cameraEditor().isVisible())
        {
            UIDashboardPanels.renderHighlightHorizontal(batcher, this.openCameraEditor.area);
        }

        if (this.host.replayEditor().isVisible())
        {
            UIDashboardPanels.renderHighlightHorizontal(batcher, this.openReplayEditor.area);
        }

        if (this.host.actionEditor().isVisible())
        {
            UIDashboardPanels.renderHighlightHorizontal(batcher, this.openActionEditor.area);
        }
    }

    public void renderLoopIcon(UIContext context, Area iconBarArea)
    {
        int x = iconBarArea.ex() - 18;
        int y = iconBarArea.ey() - UIFilmPanel.EDIT_PANEL_TOP_OFFSET_PX * 2 - 20;

        if (BBSSettings.editorLoop.get())
        {
            context.batcher.icon(Icons.REFRESH, x, y);
        }
    }

    public void renderMenuDivider(UIContext context)
    {
        Area a1 = this.openFilmMenu.area;

        context.batcher.box(a1.x + 3, a1.ey() + 4, a1.ex() - 3, a1.ey() + 5, 0x22ffffff);
    }

    public void updateMainEditorVisibility(boolean hasFilm)
    {
        UIClipsPanel cameraEditor = this.host.cameraEditor();
        UIReplaysEditor replayEditor = this.host.replayEditor();
        UIClipsPanel actionEditor = this.host.actionEditor();
        UIElement selected = this.selectedMainEditorPanel == null ? cameraEditor : this.selectedMainEditorPanel;
        boolean mainActive = this.host.isMainPanelActive();
        boolean editAreaActive = this.host.isEditAreaPanelActive();
        boolean visible = hasFilm && (mainActive || editAreaActive);
        boolean cameraVisible = visible && selected == cameraEditor;
        boolean replayVisible = visible && selected == replayEditor;
        boolean actionVisible = visible && selected == actionEditor;

        cameraEditor.setVisible(cameraVisible);
        replayEditor.setVisible(replayVisible);
        actionEditor.setVisible(actionVisible);

        cameraEditor.setTimelineVisible(mainActive && cameraVisible);
        cameraEditor.setPropertiesVisible(editAreaActive && cameraVisible);

        replayEditor.setTimelineVisible(mainActive && replayVisible);
        replayEditor.setPropertiesVisible(editAreaActive && replayVisible);

        actionEditor.setTimelineVisible(mainActive && actionVisible);
        actionEditor.setPropertiesVisible(editAreaActive && actionVisible);
    }

    public int getPanelIndex()
    {
        for (int i = 0; i < this.panels.size(); i++)
        {
            if (this.panels.get(i).isVisible())
            {
                return i;
            }
        }

        return -1;
    }

    public void showPanel(int index)
    {
        this.showPanel(this.panels.get(index));
    }

    public void showPanel(UIElement element)
    {
        int index = this.getPanelIndex();

        if (index >= 0)
        {
            this.captureTimelineViewport(this.panels.get(index));
        }

        this.selectedMainEditorPanel = element;
        this.updateMainEditorVisibility(this.host.hasFilmInCurrentTab());
        this.applyTimelineViewport(element);
        this.host.afterEditorModeChanged();
    }

    private void captureTimelineViewport(UIElement panel)
    {
        UIClipsPanel cameraEditor = this.host.cameraEditor();
        UIClipsPanel actionEditor = this.host.actionEditor();
        UIReplaysEditor replayEditor = this.host.replayEditor();

        if (panel == cameraEditor)
        {
            this.timelineXMin = cameraEditor.clips.scale.getMinValue();
            this.timelineXMax = cameraEditor.clips.scale.getMaxValue();
        }
        else if (panel == actionEditor)
        {
            this.timelineXMin = actionEditor.clips.scale.getMinValue();
            this.timelineXMax = actionEditor.clips.scale.getMaxValue();
        }
        else if (panel == replayEditor && replayEditor.keyframeEditor != null)
        {
            this.timelineXMin = replayEditor.keyframeEditor.view.getXAxis().getMinValue();
            this.timelineXMax = replayEditor.keyframeEditor.view.getXAxis().getMaxValue();
        }
    }

    private void applyTimelineViewport(UIElement panel)
    {
        if (Double.isNaN(this.timelineXMin) || Double.isNaN(this.timelineXMax) || this.timelineXMin >= this.timelineXMax)
        {
            return;
        }

        UIClipsPanel cameraEditor = this.host.cameraEditor();
        UIClipsPanel actionEditor = this.host.actionEditor();
        UIReplaysEditor replayEditor = this.host.replayEditor();

        if (panel == cameraEditor)
        {
            cameraEditor.clips.scale.view(this.timelineXMin, this.timelineXMax);
        }
        else if (panel == actionEditor)
        {
            actionEditor.clips.scale.view(this.timelineXMin, this.timelineXMax);
        }
        else if (panel == replayEditor && replayEditor.keyframeEditor != null)
        {
            replayEditor.keyframeEditor.view.getXAxis().view(this.timelineXMin, this.timelineXMax);
        }
    }

    private void toggleLayoutLock()
    {
        this.layoutLocked = !this.layoutLocked;
        this.host.dock().clearPanelDragState();
        this.updateLockButtonTooltip();
        this.host.dock().setup(true);
        this.host.refreshEditPanelOffsets();
    }

    private void updateLockButtonTooltip()
    {
        this.lockLayoutButton.tooltip(this.layoutLocked ? UIKeys.FILM_LAYOUT_UNLOCK : UIKeys.FILM_LAYOUT_LOCK, Direction.LEFT);
    }

    private MapType getFilmLayoutPresetData()
    {
        MapType data = new MapType();

        data.put("film_layout", BBSSettings.editorLayoutSettings.getFilmLayoutRoot().toData());

        return data;
    }

    private void applyFilmLayoutFromPreset(MapType data, int mouseX, int mouseY)
    {
        BaseType layoutData = data.get("film_layout");

        if (layoutData == null)
        {
            return;
        }

        EditorLayoutNode root = EditorLayoutNode.fromData(layoutData);

        if (root != null)
        {
            BBSSettings.editorLayoutSettings.setFilmLayoutRoot(root);
            this.host.dock().setup(true);
        }
    }

    private void resetFilmLayout()
    {
        this.host.dock().clearPanelDragState();
        BBSSettings.editorLayoutSettings.setFilmLayoutRoot(EditorLayoutNode.defaultFilmLayout());
        this.host.dock().setup(true);
    }
}
