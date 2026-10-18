package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * UICreatorPanel — Main visual UI builder and playground dashboard panel.
 *
 * <p>Acts as an orchestrator wiring the canvas viewport, horizontal toolbar,
 * hierarchy inspector, resizable splitter, flexible properties sidebar, and code exporter.</p>
 */
public class UICreatorPanel extends UIDashboardPanel
{
    public UIElement topBar;
    public UICreatorToolbar toolbar;
    public UICreatorCanvas canvas;
    public UICreatorHierarchyPanel hierarchy;
    public UICreatorSplitter splitter;
    public UICreatorPropertiesPanel properties;
    public final UICreatorHistory history = new UICreatorHistory();

    public UILabel titleLabel;
    public UITextbox titleInput;
    public UICirculate modeSelector;

    public int uiMode = UICreatorExporter.MODE_ELEMENT;
    public String projectTitle = UIKeys.UI_CREATOR_CUSTOM_UI.get();
    private IKey projectTitleKey = UIKeys.UI_CREATOR_CUSTOM_UI;
    private String originalProjectTitle = this.projectTitle;
    private float splitRatio = 0.40F;

    public UICreatorPanel(UIDashboard dashboard)
    {
        super(dashboard);

        /* Top Bar */
        this.topBar = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                Area a = this.area;

                if (BBSSettings.isSurfaceBlur())
                {
                    UIHomeBackground.renderAuroraSurface(context, a);
                }
                else
                {
                    context.batcher.box(a.x, a.y, a.ex(), a.ey(), BBSSettings.surfaceRecessed());
                }

                /* 1px bottom accent border */
                context.batcher.box(a.x, a.ey() - 1, a.ex(), a.ey(), BBSSettings.surfaceOutline());
                /* Subtle top highlight line */
                context.batcher.box(a.x, a.y, a.ex(), a.y + 1, 0x18FFFFFF);

                super.render(context);
            }
        };
        this.topBar.relative(this).w(1F).h(26);

        this.titleLabel = UI.label(UIKeys.PANELS_UI_CREATOR);
        this.titleLabel.relative(this.topBar).x(10).y(6);

        this.titleInput = new UITextbox((s) ->
        {
            this.projectTitleKey = s != null && !s.trim().isEmpty() ? IKey.raw(s.trim()) : UIKeys.UI_CREATOR_CUSTOM_UI;
            this.projectTitle = this.projectTitleKey.get();
            this.originalProjectTitle = this.projectTitle;
        });
        this.titleInput.setText(this.projectTitle);
        this.titleInput.relative(this.topBar).x(80).y(3).wh(100, 20);

        this.modeSelector = new UICirculate((b) ->
        {
            this.uiMode = b.getValue();
        });

        for (IKey modeName : UICreatorExporter.MODE_NAMES)
        {
            this.modeSelector.addLabel(modeName);
        }

        this.modeSelector.setValue(this.uiMode);
        this.modeSelector.relative(this.topBar).x(185).y(3).w(130);

        /* Actions: Open, Export, Capture, Clear, History */
        UIIcon openBtn = new UIIcon(Icons.FOLDER, (b) ->
        {
            UIOverlay.addOverlay(this.getContext(), new UIOpenUIOverlayPanel(this), 440, 300);
        });
        openBtn.relative(this.topBar).x(320).y(3).wh(20, 20);

        UIIcon exportBtn = new UIIcon(Icons.SAVE, (b) -> this.exportCode());
        exportBtn.tooltip(UIKeys.UI_CREATOR_EXPORT_JAVA_CODE_LOSSLESS_PROJECT_CTRL_S);
        exportBtn.relative(this.topBar).x(345).y(3).wh(20, 20);

        UIIcon captureBtn = new UIIcon(Icons.LOOKING, (b) ->
        {
            boolean ok = UICreatorImporter.captureActiveUI(this);

            if (!ok)
            {
                UIOverlay.addOverlay(this.getContext(), new UIMessageOverlayPanel(
                    UIKeys.UI_CREATOR_CAPTURE_LIVE_IN_GAME_UI,
                    UIKeys.UI_CREATOR_NO_ACTIVE_BBS_UI_FOUND_BEHIND_THIS_PANEL_TO_CAPTURE
                ), 280, 150);
            }
        });
        captureBtn.tooltip(UIKeys.UI_CREATOR_CAPTURE_LIVE_IN_GAME_UI);
        captureBtn.relative(this.topBar).x(370).y(3).wh(20, 20);

        UIIcon clearBtn = new UIIcon(Icons.CLOSE, (b) ->
        {
            this.saveHistoryState();
            this.clearCanvas();
        });
        clearBtn.tooltip(UIKeys.UI_CREATOR_CLEAR_CANVAS);
        clearBtn.relative(this.topBar).x(395).y(3).wh(20, 20);

        UIIcon undoBtn = new UIIcon(Icons.REFRESH, (b) -> this.undo());
        undoBtn.tooltip(UIKeys.UI_CREATOR_UNDO_CTRL_Z);
        undoBtn.relative(this.topBar).x(425).y(3).wh(20, 20);

        UIIcon redoBtn = new UIIcon(Icons.PLAY, (b) -> this.redo());
        redoBtn.tooltip(UIKeys.UI_CREATOR_REDO_CTRL_Y);
        redoBtn.relative(this.topBar).x(450).y(3).wh(20, 20);

        UIIcon groupBtn = new UIIcon(Icons.SHAPES, (b) -> this.groupSelected());
        groupBtn.tooltip(UIKeys.UI_CREATOR_GROUP_SELECTION_INTO_CONTAINER_CTRL_G);
        groupBtn.relative(this.topBar).x(475).y(3).wh(20, 20);

        /* Viewport configuration */
        UICirculate ratio = new UICirculate((b) -> this.canvas.setRatioIndex(b.getValue()));

        for (UICreatorCanvas.ScreenRatioPreset preset : UICreatorCanvas.RATIO_PRESETS)
        {
            ratio.addLabel(preset.label);
        }

        ratio.relative(this.topBar).x(1F, -310).y(3).w(130);

        UICirculate grid = new UICirculate((b) ->
        {
            int[] sizes = new int[] { 1, 5, 10, 20 };
            int idx = b.getValue();

            this.canvas.setGridSize(sizes[idx % sizes.length]);
        });
        grid.addLabel(UIKeys.UI_CREATOR_GRID_OFF);
        grid.addLabel(UIKeys.UI_CREATOR_GRID_5PX);
        grid.addLabel(UIKeys.UI_CREATOR_GRID_10PX);
        grid.addLabel(UIKeys.UI_CREATOR_GRID_20PX);
        grid.setValue(1);
        grid.relative(this.topBar).x(1F, -170).y(3).w(85);

        UIIcon resetView = new UIIcon(Icons.FULLSCREEN, (b) -> this.canvas.resetView());
        resetView.tooltip(UIKeys.UI_CREATOR_RESET_VIEW_100_ZOOM_CENTER);
        resetView.relative(this.topBar).x(1F, -75).y(3).wh(20, 20);

        this.topBar.add(
            this.titleLabel,
            this.titleInput,
            this.modeSelector,
            openBtn,
            exportBtn,
            captureBtn,
            clearBtn,
            undoBtn,
            redoBtn,
            groupBtn,
            ratio,
            grid,
            resetView
        );

        /* Horizontal Toolbar Strip */
        this.toolbar = new UICreatorToolbar(this);
        this.toolbar.relative(this).y(26).w(1F).h(26);

        /* Center: Canvas Viewport (expanded to x=0, gaining 140px width) */
        this.canvas = new UICreatorCanvas();
        this.canvas.relative(this).x(0).y(52).w(1F, -220).h(1F, -52);

        /* Right: Hierarchy, Splitter & Flexible Properties */
        UIElement rightSide = new UIElement();
        rightSide.relative(this).x(1F, -220).y(26).w(220).h(1F, -26);

        this.hierarchy = new UICreatorHierarchyPanel(
            (elem) ->
            {
                this.canvas.select(elem);
                this.properties.setTarget(elem);
            },
            this::deleteSelected
        );
        this.hierarchy.relative(rightSide).w(1F).h(this.splitRatio);

        this.splitter = new UICreatorSplitter((ratioVal) ->
        {
            this.splitRatio = ratioVal;
            this.hierarchy.h(this.splitRatio);
            this.splitter.y(this.splitRatio);
            this.properties.y(this.splitRatio, 6).h(1F - this.splitRatio, -6);
            rightSide.resize();
        });
        this.splitter.setSplit(this.splitRatio);
        this.splitter.relative(rightSide).y(this.splitRatio).w(1F).h(6);

        this.properties = new UICreatorPropertiesPanel(
            this.canvas.content,
            () ->
            {
                this.hierarchy.rebuild(this.canvas.content);
            }
        );
        this.properties.relative(rightSide).y(this.splitRatio, 6).w(1F).h(1F - this.splitRatio, -6);

        rightSide.add(this.hierarchy, this.splitter, this.properties);

        /* Connect canvas selection sync and event hooks */
        this.canvas.setOnSelectionChanged((elem) ->
        {
            this.hierarchy.select(elem);
            this.properties.setTarget(elem);
        });

        this.canvas.setOnElementSpawned((elem) ->
        {
            this.hierarchy.rebuild(this.canvas.content);
            this.properties.setTarget(elem);
        });

        this.canvas.setOnSceneModified(this::saveHistoryState);

        this.canvas.gizmo.setOnChange(() ->
        {
            this.saveHistoryState();
            this.properties.syncFromTarget();
        });

        this.add(this.topBar, this.toolbar, this.canvas, rightSide);
    }

    public void clearCanvas()
    {
        this.canvas.content.removeAll();
        this.canvas.select(null);
        this.hierarchy.rebuild(this.canvas.content);
        this.properties.setTarget(null);
        this.canvas.resize();
    }

    public void setUIMode(int mode)
    {
        this.uiMode = Math.max(0, Math.min(mode, UICreatorExporter.MODE_NAMES.length - 1));

        if (this.modeSelector != null)
        {
            this.modeSelector.setValue(this.uiMode);
        }
    }

    public void setProjectTitle(String title)
    {
        this.setProjectTitle(title != null && !title.trim().isEmpty() ? IKey.raw(title.trim()) : UIKeys.UI_CREATOR_CUSTOM_UI);
    }

    public IKey getProjectTitleKey()
    {
        return this.projectTitle.equals(this.originalProjectTitle) ? this.projectTitleKey : IKey.raw(this.projectTitle);
    }

    public void setProjectTitle(IKey title)
    {
        this.projectTitleKey = title;
        this.projectTitle = title.get();
        this.originalProjectTitle = this.projectTitle;

        if (this.titleInput != null)
        {
            this.titleInput.setText(this.projectTitle);
        }
    }

    public void refreshHierarchy()
    {
        this.hierarchy.rebuild(this.canvas.content);
        if (this.canvas.getSelectedElement() != null)
        {
            this.hierarchy.select(this.canvas.getSelectedElement());
        }
    }

    public void spawnElement(UIElement element)
    {
        this.spawnElementAt(element, -1, -1);
    }

    public void spawnElementAt(UIElement element, int localX, int localY)
    {
        if (element == null)
        {
            return;
        }

        this.saveHistoryState();

        UIElement selected = this.canvas.getSelectedElement();
        UIElement targetContainer = (selected instanceof UICreatorContainer ctn) ? ctn : this.canvas.content;

        int targetW = targetContainer.area.w > 0 ? targetContainer.area.w : 300;
        int targetH = targetContainer.area.h > 0 ? targetContainer.area.h : 200;
        int ew = element.getFlex().w.offset > 0 ? element.getFlex().w.offset : (element.area.w > 0 ? element.area.w : 80);
        int eh = element.getFlex().h.offset > 0 ? element.getFlex().h.offset : (element.area.h > 0 ? element.area.h : 20);

        int targetOriginX = targetContainer.area.x;
        int targetOriginY = targetContainer.area.y;

        int spawnX = localX >= 0 ? (localX - targetOriginX) : Math.max(10, (targetW - ew) / 2 + (int) (Math.random() * 40 - 20));
        int spawnY = localY >= 0 ? (localY - targetOriginY) : Math.max(10, (targetH - eh) / 2 + (int) (Math.random() * 40 - 20));

        element.relative(targetContainer).xy(spawnX, spawnY);
        targetContainer.add(element);

        this.canvas.select(element);
        this.refreshHierarchy();
        this.properties.setTarget(element);
        this.canvas.resize();
    }

    public void exportCode()
    {
        String code = UICreatorExporter.export(this.canvas.content, this.uiMode, this.getProjectTitleKey(), this.canvas.getRatioIndex());
        UIOverlay.addOverlay(this.getContext(), new UIMessageOverlayPanel(
            UIKeys.UI_CREATOR_UI_EXPORTED_SUCCESSFULLY,
            UIKeys.UI_CREATOR_SAVED_TO_RUN_BBS_EXPORT_AND_COPIED_TO_CLIPBOARD
        ), 300, 150);
    }

    public void saveHistoryState()
    {
        MapType snapshot = UICreatorExporter.toData(this.canvas.content, this.uiMode, this.getProjectTitleKey(), this.canvas.getRatioIndex());
        this.history.push(snapshot);
    }

    private void undo()
    {
        if (this.history.canUndo())
        {
            MapType current = UICreatorExporter.toData(this.canvas.content, this.uiMode, this.getProjectTitleKey(), this.canvas.getRatioIndex());
            MapType previous = this.history.undo(current);

            if (previous != null)
            {
                UICreatorImporter.importFromData(previous, this, false);
            }
        }
    }

    private void redo()
    {
        if (this.history.canRedo())
        {
            MapType current = UICreatorExporter.toData(this.canvas.content, this.uiMode, this.getProjectTitleKey(), this.canvas.getRatioIndex());
            MapType next = this.history.redo(current);

            if (next != null)
            {
                UICreatorImporter.importFromData(next, this, false);
            }
        }
    }

    public void deleteSelected()
    {
        Set<UIElement> multi = this.canvas.getMultiSelection();

        if (!multi.isEmpty())
        {
            this.saveHistoryState();

            for (UIElement elem : new ArrayList<>(multi))
            {
                elem.removeFromParent();
            }

            this.canvas.select(null);
            this.hierarchy.rebuild(this.canvas.content);
            this.properties.setTarget(null);
            this.canvas.resize();
        }
        else
        {
            UIElement selected = this.canvas.getSelectedElement();

            if (selected != null)
            {
                this.saveHistoryState();
                selected.removeFromParent();
                this.canvas.select(null);
                this.hierarchy.rebuild(this.canvas.content);
                this.properties.setTarget(null);
                this.canvas.resize();
            }
        }
    }

    public void duplicateSelected()
    {
        Set<UIElement> multi = this.canvas.getMultiSelection();

        if (!multi.isEmpty())
        {
            this.saveHistoryState();
            List<UIElement> dupes = UICreatorOperations.duplicateElements(multi, this.canvas.content);
            if (!dupes.isEmpty())
            {
                this.canvas.select(dupes.get(0));
            }
            this.refreshHierarchy();
            this.properties.setTarget(this.canvas.getSelectedElement());
            this.canvas.resize();
        }
        else
        {
            UIElement selected = this.canvas.getSelectedElement();

            if (selected != null)
            {
                this.saveHistoryState();
                List<UIElement> dupes = UICreatorOperations.duplicateElements(Collections.singleton(selected), this.canvas.content);
                if (!dupes.isEmpty())
                {
                    this.canvas.select(dupes.get(0));
                }
                this.refreshHierarchy();
                this.properties.setTarget(this.canvas.getSelectedElement());
                this.canvas.resize();
            }
        }
    }

    public void groupSelected()
    {
        if (!this.canvas.getMultiSelection().isEmpty())
        {
            this.saveHistoryState();
            UICreatorContainer c = UICreatorOperations.groupIntoContainer(this.canvas.getMultiSelection(), this.canvas.content);

            if (c != null)
            {
                this.canvas.select(c);
                this.refreshHierarchy();
                this.canvas.resize();
            }
        }
    }

    public boolean nudgeSelected(int dx, int dy)
    {
        Set<UIElement> multi = this.canvas.getMultiSelection();

        if (!multi.isEmpty())
        {
            this.saveHistoryState();

            for (UIElement elem : multi)
            {
                elem.x(elem.getFlex().x.offset + dx);
                elem.y(elem.getFlex().y.offset + dy);
            }

            this.canvas.resize();
            this.properties.syncFromTarget();

            return true;
        }

        UIElement selected = this.canvas.getSelectedElement();

        if (selected != null)
        {
            this.saveHistoryState();
            selected.x(selected.getFlex().x.offset + dx);
            selected.y(selected.getFlex().y.offset + dy);
            this.canvas.resize();
            this.properties.syncFromTarget();

            return true;
        }

        return false;
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        boolean ctrl = Window.isCtrlPressed();
        boolean shift = Window.isShiftPressed();

        if (ctrl)
        {
            if (context.isPressed(InputCodes.KEY_Z))
            {
                if (shift)
                {
                    this.redo();
                }
                else
                {
                    this.undo();
                }

                return true;
            }

            if (context.isPressed(InputCodes.KEY_Y))
            {
                this.redo();

                return true;
            }

            if (context.isPressed(InputCodes.KEY_S))
            {
                this.exportCode();

                return true;
            }

            if (context.isPressed(InputCodes.KEY_D))
            {
                this.duplicateSelected();

                return true;
            }

            if (context.isPressed(InputCodes.KEY_G))
            {
                this.groupSelected();

                return true;
            }

            if (context.isPressed(InputCodes.KEY_C))
            {
                Set<UIElement> multi = this.canvas.getMultiSelection();

                if (!multi.isEmpty())
                {
                    UICreatorOperations.copyElements(multi);
                }
                else if (this.canvas.getSelectedElement() != null)
                {
                    UICreatorOperations.copyElement(this.canvas.getSelectedElement());
                }

                return true;
            }

            if (context.isPressed(InputCodes.KEY_V))
            {
                if (UICreatorOperations.hasClipboard())
                {
                    this.saveHistoryState();
                    List<UIElement> pasted = UICreatorOperations.pasteElements(this.canvas.content, -1, -1);

                    if (!pasted.isEmpty())
                    {
                        this.canvas.select(pasted.get(0));
                        this.refreshHierarchy();
                        this.properties.setTarget(pasted.get(0));
                    }
                }

                return true;
            }

            if (context.isPressed(InputCodes.KEY_X))
            {
                Set<UIElement> multi = this.canvas.getMultiSelection();

                if (!multi.isEmpty())
                {
                    this.saveHistoryState();
                    UICreatorOperations.copyElements(multi);
                    this.deleteSelected();
                }
                else if (this.canvas.getSelectedElement() != null)
                {
                    this.saveHistoryState();
                    UICreatorOperations.copyElement(this.canvas.getSelectedElement());
                    this.deleteSelected();
                }

                return true;
            }

            if (context.isPressed(InputCodes.KEY_A))
            {
                this.canvas.selectAll();

                return true;
            }
        }

        if (context.isPressed(InputCodes.KEY_DELETE) || context.isPressed(InputCodes.KEY_BACKSPACE))
        {
            this.deleteSelected();

            return true;
        }

        int step = shift ? 10 : 1;

        if (context.isPressed(InputCodes.KEY_LEFT))
        {
            return this.nudgeSelected(-step, 0);
        }

        if (context.isPressed(InputCodes.KEY_RIGHT))
        {
            return this.nudgeSelected(step, 0);
        }

        if (context.isPressed(InputCodes.KEY_UP))
        {
            return this.nudgeSelected(0, -step);
        }

        if (context.isPressed(InputCodes.KEY_DOWN))
        {
            return this.nudgeSelected(0, step);
        }

        return super.subKeyPressed(context);
    }

    @Override
    public boolean needsBackground()
    {
        return true;
    }

    @Override
    public void render(UIContext context)
    {
        if (this.projectTitle.equals(this.originalProjectTitle) && !this.projectTitle.equals(this.projectTitleKey.get()))
        {
            this.setProjectTitle(this.projectTitleKey);
        }

        Area area = this.area;

        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, area);
        }
        else
        {
            context.batcher.box(area.x, area.y, area.ex(), area.ey(), BBSSettings.baseSurface());
        }

        super.render(context);
    }

    @Override
    public void renderPanelBackground(UIContext context)
    {
        Area area = this.area;

        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, area);
        }
        else
        {
            context.batcher.box(area.x, area.y, area.ex(), area.ey(), BBSSettings.surfaceDark());
        }

        /* Top bar surface wash */
        context.batcher.box(this.topBar.area.x, this.topBar.area.y, this.topBar.area.ex(), this.topBar.area.ey(), BBSSettings.surfaceOutline());
    }
}
