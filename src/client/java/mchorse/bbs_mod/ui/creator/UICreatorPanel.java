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

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Set;

/**
 * UICreatorPanel — Main visual UI builder and playground dashboard panel.
 *
 * <p>Acts as an orchestrator wiring the canvas viewport, component palette,
 * hierarchy inspector, properties sidebar, code exporter, and live screen capture.</p>
 */
public class UICreatorPanel extends UIDashboardPanel
{
    public UIElement topBar;
    public UICreatorPalette palette;
    public UICreatorCanvas canvas;
    public UICreatorHierarchyPanel hierarchy;
    public UICreatorPropertiesPanel properties;
    public final UICreatorHistory history = new UICreatorHistory();

    public UILabel titleLabel;
    public UITextbox titleInput;
    public UICirculate modeSelector;

    public int uiMode = UICreatorExporter.MODE_ELEMENT;
    public String projectTitle = "Custom UI";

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
            this.projectTitle = s != null && !s.trim().isEmpty() ? s.trim() : "Custom UI";
        });
        this.titleInput.setText(this.projectTitle);
        this.titleInput.relative(this.topBar).x(80).y(3).wh(100, 20);

        this.modeSelector = new UICirculate((b) ->
        {
            this.uiMode = b.getValue();
        });

        for (String modeName : UICreatorExporter.MODE_NAMES)
        {
            this.modeSelector.addLabel(IKey.raw(modeName));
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
        exportBtn.tooltip(IKey.raw("Export Java Code & Lossless Project (Ctrl+S)"));
        exportBtn.relative(this.topBar).x(345).y(3).wh(20, 20);

        UIIcon captureBtn = new UIIcon(Icons.LOOKING, (b) ->
        {
            boolean ok = UICreatorImporter.captureActiveUI(this);

            if (!ok)
            {
                UIOverlay.addOverlay(this.getContext(), new UIMessageOverlayPanel(
                    IKey.raw("Capture Live In-Game UI"),
                    IKey.raw("No active BBS UI found behind this panel to capture.")
                ), 280, 150);
            }
        });
        captureBtn.tooltip(IKey.raw("Capture & Clone Active In-Game UI"));
        captureBtn.relative(this.topBar).x(370).y(3).wh(20, 20);

        UIIcon clearBtn = new UIIcon(Icons.CLOSE, (b) ->
        {
            this.saveHistoryState();
            this.clearCanvas();
        });
        clearBtn.tooltip(IKey.raw("Clear Canvas"));
        clearBtn.relative(this.topBar).x(395).y(3).wh(20, 20);

        UIIcon undoBtn = new UIIcon(Icons.REFRESH, (b) -> this.undo());
        undoBtn.tooltip(IKey.raw("Undo (Ctrl+Z)"));
        undoBtn.relative(this.topBar).x(425).y(3).wh(20, 20);

        UIIcon redoBtn = new UIIcon(Icons.PLAY, (b) -> this.redo());
        redoBtn.tooltip(IKey.raw("Redo (Ctrl+Y)"));
        redoBtn.relative(this.topBar).x(450).y(3).wh(20, 20);

        UIIcon groupBtn = new UIIcon(Icons.SHAPES, (b) -> this.groupSelected());
        groupBtn.tooltip(IKey.raw("Group Selection into Container (Ctrl+G)"));
        groupBtn.relative(this.topBar).x(475).y(3).wh(20, 20);

        /* Viewport configuration */
        UICirculate ratio = new UICirculate((b) -> this.canvas.setRatioIndex(b.getValue()));

        for (UICreatorCanvas.ScreenRatioPreset preset : UICreatorCanvas.RATIO_PRESETS)
        {
            ratio.addLabel(IKey.raw(preset.label));
        }

        ratio.relative(this.topBar).x(1F, -310).y(3).w(130);

        UICirculate grid = new UICirculate((b) ->
        {
            int[] sizes = new int[] { 1, 5, 10, 20 };
            int idx = b.getValue();

            this.canvas.setGridSize(sizes[idx % sizes.length]);
        });
        grid.addLabel(IKey.raw("Grid: Off"));
        grid.addLabel(IKey.raw("Grid: 5px"));
        grid.addLabel(IKey.raw("Grid: 10px"));
        grid.addLabel(IKey.raw("Grid: 20px"));
        grid.setValue(1);
        grid.relative(this.topBar).x(1F, -170).y(3).w(85);

        UIIcon resetView = new UIIcon(Icons.FULLSCREEN, (b) -> this.canvas.resetView());
        resetView.tooltip(IKey.raw("Reset View (100% Zoom / Center)"));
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

        /* Left: Palette */
        this.palette = new UICreatorPalette(this::spawnElement);
        this.palette.relative(this).y(26).w(140).h(1F, -26);

        /* Center: Canvas Viewport */
        this.canvas = new UICreatorCanvas();
        this.canvas.relative(this).x(140).y(26).w(1F, -340).h(1F, -26);

        /* Right: Hierarchy & Properties */
        UIElement rightSide = new UIElement();
        rightSide.relative(this).x(1F, -200).y(26).w(200).h(1F, -26);

        this.hierarchy = new UICreatorHierarchyPanel(
            (elem) ->
            {
                this.canvas.select(elem);
                this.properties.setTarget(elem);
            },
            this::deleteSelected
        );
        this.hierarchy.relative(rightSide).w(1F).h(0.42F);

        this.properties = new UICreatorPropertiesPanel(
            this.canvas.content,
            () ->
            {
                this.hierarchy.rebuild(this.canvas.content);
            }
        );
        this.properties.relative(rightSide).y(0.42F).w(1F).h(0.58F);

        rightSide.add(this.hierarchy, this.properties);

        /* Connect canvas selection sync */
        this.canvas.setOnSelectionChanged((elem) ->
        {
            this.hierarchy.select(elem);
            this.properties.setTarget(elem);
        });

        this.canvas.gizmo.setOnChange(() ->
        {
            this.saveHistoryState();
            this.properties.syncFromTarget();
        });

        this.add(this.topBar, this.palette, this.canvas, rightSide);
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
        this.projectTitle = title != null && !title.trim().isEmpty() ? title.trim() : "Custom UI";

        if (this.titleInput != null)
        {
            this.titleInput.setText(this.projectTitle);
        }
    }

    public void refreshHierarchy()
    {
        this.hierarchy.rebuild(this.canvas.content);
    }

    private void spawnElement(UIElement element)
    {
        this.saveHistoryState();

        UIElement selected = this.canvas.getSelectedElement();
        UIElement targetContainer = (selected instanceof UICreatorContainer ctn) ? ctn : this.canvas.content;

        int targetW = targetContainer.area.w > 0 ? targetContainer.area.w : 300;
        int targetH = targetContainer.area.h > 0 ? targetContainer.area.h : 200;
        int ew = element.getFlex().w.offset > 0 ? element.getFlex().w.offset : (element.area.w > 0 ? element.area.w : 80);
        int eh = element.getFlex().h.offset > 0 ? element.getFlex().h.offset : (element.area.h > 0 ? element.area.h : 20);

        int spawnX = Math.max(10, (targetW - ew) / 2 + (int) (Math.random() * 40 - 20));
        int spawnY = Math.max(10, (targetH - eh) / 2 + (int) (Math.random() * 40 - 20));

        element.relative(targetContainer).xy(spawnX, spawnY);
        targetContainer.add(element);

        this.canvas.select(element);
        this.hierarchy.rebuild(this.canvas.content);
        this.properties.setTarget(element);
        this.canvas.resize();
    }

    public void exportCode()
    {
        String code = UICreatorExporter.export(this.canvas.content, this.uiMode, this.projectTitle, this.canvas.getRatioIndex());
        UIOverlay.addOverlay(this.getContext(), new UIMessageOverlayPanel(
            IKey.raw("UI Exported Successfully"),
            IKey.raw("Saved to run/bbs_export/ and copied to clipboard!")
        ), 300, 150);
    }

    public void saveHistoryState()
    {
        MapType snapshot = UICreatorExporter.toData(this.canvas.content, this.uiMode, this.projectTitle, this.canvas.getRatioIndex());
        this.history.push(snapshot);
    }

    private void undo()
    {
        if (this.history.canUndo())
        {
            MapType current = UICreatorExporter.toData(this.canvas.content, this.uiMode, this.projectTitle, this.canvas.getRatioIndex());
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
            MapType current = UICreatorExporter.toData(this.canvas.content, this.uiMode, this.projectTitle, this.canvas.getRatioIndex());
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
        UIElement selected = this.canvas.getSelectedElement();

        if (selected != null)
        {
            this.saveHistoryState();
            MapType data = UICreatorExporter.elementToData(selected);
            UIElement copy = UICreatorImporter.elementFromData(data);

            if (copy != null)
            {
                UIElement parent = selected.hasParent() ? selected.getParent() : this.canvas.content;
                int ox = selected.getFlex().x.offset + 10;
                int oy = selected.getFlex().y.offset + 10;

                copy.relative(parent).xy(ox, oy);
                parent.add(copy);

                this.canvas.select(copy);
                this.hierarchy.rebuild(this.canvas.content);
                this.properties.setTarget(copy);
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
                this.hierarchy.rebuild(this.canvas.content);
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
            if (context.isPressed(GLFW.GLFW_KEY_Z))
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

            if (context.isPressed(GLFW.GLFW_KEY_Y))
            {
                this.redo();

                return true;
            }

            if (context.isPressed(GLFW.GLFW_KEY_S))
            {
                this.exportCode();

                return true;
            }

            if (context.isPressed(GLFW.GLFW_KEY_D))
            {
                this.duplicateSelected();

                return true;
            }

            if (context.isPressed(GLFW.GLFW_KEY_G))
            {
                this.groupSelected();

                return true;
            }
        }

        if (context.isPressed(GLFW.GLFW_KEY_DELETE) || context.isPressed(GLFW.GLFW_KEY_BACKSPACE))
        {
            this.deleteSelected();

            return true;
        }

        int step = shift ? 10 : 1;

        if (context.isPressed(GLFW.GLFW_KEY_LEFT))
        {
            return this.nudgeSelected(-step, 0);
        }

        if (context.isPressed(GLFW.GLFW_KEY_RIGHT))
        {
            return this.nudgeSelected(step, 0);
        }

        if (context.isPressed(GLFW.GLFW_KEY_UP))
        {
            return this.nudgeSelected(0, -step);
        }

        if (context.isPressed(GLFW.GLFW_KEY_DOWN))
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
