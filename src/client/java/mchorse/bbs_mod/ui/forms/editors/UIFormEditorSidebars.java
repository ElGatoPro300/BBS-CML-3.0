package mchorse.bbs_mod.ui.forms.editors;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.elements.utils.UIDraggable;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Dual-sidebar layout for {@link UIFormEditor}: split persistence, left outliner/body
 * split, rail resizers, states-timeline insets, and toggle-both visibility.
 */
public class UIFormEditorSidebars
{
    private static final String SPLIT_TREE_WIDTH = "form_editor.tree_width";
    private static final String SPLIT_INSPECTOR_WIDTH = "form_editor.inspector_width";
    private static final String SPLIT_OUTLINER = "form_editor.outliner_split";

    private static boolean TOGGLED = true;

    private final UIFormEditor editor;

    private float treeWidth = 0.22F;
    private float inspectorWidth = 0.22F;

    public UIFormEditorSidebars(UIFormEditor editor)
    {
        this.editor = editor;
    }

    public float getTreeWidth()
    {
        return this.treeWidth;
    }

    public float getInspectorWidth()
    {
        return this.inspectorWidth;
    }

    public Area getPreviewArea()
    {
        int left = this.editor.forms.isVisible() ? this.editor.forms.area.ex() : this.editor.area.x;
        int right = this.editor.rightSidebar.isVisible() ? this.editor.rightSidebar.area.x : this.editor.area.ex();
        int bottom = this.editor.statesEditor.isVisible() ? this.editor.statesEditor.area.y : this.editor.area.ey();
        return new Area(left, this.editor.area.y, Math.max(1, right - left), Math.max(1, bottom - this.editor.area.y));
    }

    public static boolean isToggled()
    {
        return TOGGLED;
    }

    public static void setToggled(boolean toggled)
    {
        TOGGLED = toggled;
    }

    public void loadSplits()
    {
        if (BBSSettings.editorLayoutSettings == null)
        {
            return;
        }

        this.treeWidth = MathUtils.clamp(BBSSettings.editorLayoutSettings.getSplitSize(SPLIT_TREE_WIDTH, this.treeWidth), 0.12F, 0.4F);
        this.inspectorWidth = MathUtils.clamp(BBSSettings.editorLayoutSettings.getSplitSize(SPLIT_INSPECTOR_WIDTH, this.inspectorWidth), 0.15F, 0.45F);
        this.editor.outlinerSplitRatio = MathUtils.clamp(BBSSettings.editorLayoutSettings.getSplitSize(SPLIT_OUTLINER, this.editor.outlinerSplitRatio), 0.15F, 0.85F);
    }

    public void persistSplit(String key, float value)
    {
        if (BBSSettings.editorLayoutSettings != null)
        {
            BBSSettings.editorLayoutSettings.setSplitSize(key, value);
        }
    }

    public UIDraggable createOutlinerSplitter()
    {
        UIDraggable splitter = new UIDraggable((context) ->
        {
            int diff = context.mouseY - this.editor.forms.area.y;
            float f = diff / (float) this.editor.forms.area.h;

            this.editor.outlinerSplitRatio = MathUtils.clamp(f, 0.2F, 0.8F);
            this.updateLeftSplit();
        });

        splitter.rendering((context) ->
        {
            float alpha = (splitter.isDragging() || splitter.area.isInside(context)) ? 0.75F : 0.45F;
            int color = Colors.setA(BBSSettings.primaryColor.get(), alpha);

            context.batcher.box(splitter.area.x, splitter.area.y + 2, splitter.area.ex(), splitter.area.ey() - 2, color);
        }).dragEnd(() -> this.persistSplit(SPLIT_OUTLINER, this.editor.outlinerSplitRatio));
        splitter.relative(this.editor.forms).y(this.editor.outlinerSplitRatio).w(1F).h(6).anchor(0F, 0.5F);
        splitter.setVisible(false);

        return splitter;
    }

    public UIDraggable createTreeResizer()
    {
        UIDraggable resizer = new UIDraggable((context) ->
        {
            int diff = context.mouseX - this.editor.forms.area.x;
            float f = diff / (float) this.editor.area.w;

            this.treeWidth = MathUtils.clamp(f, 0.12F, 0.4F);
            this.editor.forms.w(this.treeWidth).resize();
            this.updateLeftSplit();
            this.updateStatesEditorLayout();
            this.editor.resize();
        }).dragEnd(() -> this.persistSplit(SPLIT_TREE_WIDTH, this.treeWidth));

        resizer.relative(this.editor.forms).x(1F).y(0.5F).w(6).h(40).anchor(0.5F, 0.5F);

        return resizer;
    }

    public UIDraggable createInspectorResizer()
    {
        UIDraggable resizer = new UIDraggable((context) ->
        {
            int diff = this.editor.area.ex() - context.mouseX;
            float f = diff / (float) this.editor.area.w;

            this.inspectorWidth = MathUtils.clamp(f, 0.15F, 0.45F);
            this.editor.rightSidebar.w(this.inspectorWidth).resize();
            this.updateStatesEditorLayout();
            this.editor.resize();
        }).dragEnd(() -> this.persistSplit(SPLIT_INSPECTOR_WIDTH, this.inspectorWidth));

        resizer.relative(this.editor.rightSidebar).x(0F).y(0.5F).w(6).h(40).anchor(0.5F, 0.5F);

        return resizer;
    }

    public UIRenderable createBackground()
    {
        return new UIRenderable((context) ->
        {
            int outline = BBSSettings.outlineFor(BBSSettings.surfaceDark());

            if (this.editor.forms.isVisible())
            {
                if (BBSSettings.isSurfaceBlur())
                {
                    UIHomeBackground.renderAuroraSurface(context, this.editor.forms.area);
                }
                else
                {
                    this.editor.forms.area.render(context.batcher, BBSSettings.surfaceDark());
                }

                context.batcher.box(this.editor.forms.area.ex() - 1, this.editor.forms.area.y, this.editor.forms.area.ex(), this.editor.forms.area.ey(), outline);
            }

            if (this.editor.rightSidebar.isVisible())
            {
                if (BBSSettings.isSurfaceBlur())
                {
                    UIHomeBackground.renderAuroraSurface(context, this.editor.rightSidebar.area);
                }
                else
                {
                    this.editor.rightSidebar.area.render(context.batcher, BBSSettings.surfaceDark());
                }

                context.batcher.box(this.editor.rightSidebar.area.x, this.editor.rightSidebar.area.y, this.editor.rightSidebar.area.x + 1, this.editor.rightSidebar.area.ey(), outline);
            }
        });
    }

    public void applyInitialVisibility()
    {
        if (!TOGGLED)
        {
            this.editor.forms.setVisible(false);
            this.editor.rightSidebar.setVisible(false);
        }
    }

    public void toggleSidebar()
    {
        boolean visible = !(this.editor.forms.isVisible() || this.editor.rightSidebar.isVisible());

        this.editor.forms.setVisible(visible);
        this.editor.rightSidebar.setVisible(visible);
        this.updateStatesEditorLayout();
        this.editor.resize();
    }

    /**
     * When a body part is selected, tree / body share {@link UIFormEditor#outlinerSplitRatio};
     * otherwise the outliner fills the left rail.
     */
    public void updateLeftSplit()
    {
        boolean showBody = this.editor.bodyPartEditor != null && this.editor.bodyPartEditor.isVisible();

        if (showBody)
        {
            this.editor.outliner.h(this.editor.outlinerSplitRatio);
            this.editor.outlinerSplitter.y(this.editor.outlinerSplitRatio).setVisible(true);
            this.editor.bodyPartEditor.y(this.editor.outlinerSplitRatio).h(1F - this.editor.outlinerSplitRatio);
        }
        else
        {
            this.editor.outliner.h(1F);

            if (this.editor.outlinerSplitter != null)
            {
                this.editor.outlinerSplitter.setVisible(false);
            }
        }

        this.editor.forms.resize();
    }

    public void updateStatesEditorLayout()
    {
        if (this.editor.statesEditor == null)
        {
            return;
        }

        float vSize = BBSSettings.editorLayoutSettings.getStateEditorSizeV();
        boolean leftOpen = this.editor.forms != null && this.editor.forms.isVisible();
        boolean rightOpen = this.editor.rightSidebar != null && this.editor.rightSidebar.isVisible();
        int leftInset = leftOpen ? Math.max(0, this.editor.forms.area.ex() - this.editor.area.x) : 0;

        this.editor.statesEditor.resetFlex().relative(this.editor).x(leftInset).y(1F).h(vSize).anchorY(1F);

        if (rightOpen)
        {
            this.editor.statesEditor.wTo(this.editor.rightSidebar.area);
        }
        else
        {
            this.editor.statesEditor.w(1F, -leftInset);
        }

        if (this.editor.icons != null)
        {
            this.editor.icons.post(null);
            int length = Math.max(1, this.editor.icons.getChildren().size()) * 20;

            if (this.editor.statesEditor.isVisible())
            {
                this.editor.icons.row(0);
                this.editor.icons.relative(this.editor.forms).x(1F, 8).y(1F - vSize, -8).w(length).h(20).anchorY(1F);
            }
            else
            {
                this.editor.icons.column(0).vertical().stretch().height(20);
                this.editor.icons.relative(this.editor.forms).x(1F, 8).y(1F, -8).w(20).h(length).anchorY(1F);
            }

            /* The settings of the model have panels of their own size */
            if (this.editor.modelSettings.isOpen())
            {
                this.editor.icons.relative(this.editor.modelSettings.getView().preview()).x(0, 8);
            }

            this.editor.icons.resize();
        }

        if (this.editor.keyframeModeBtn != null)
        {
            this.editor.keyframeModeBtn.setEnabled(this.editor.statesEditor.isVisible());

            if (!this.editor.statesEditor.isVisible() && this.editor.getInspectorMode() == UIFormEditor.InspectorMode.KEYFRAME)
            {
                this.editor.setInspectorMode(UIFormEditor.InspectorMode.FORM);
            }
        }

        if (this.editor.openStateEditor != null)
        {
            this.editor.openStateEditor.active(this.editor.statesEditor.isVisible());
        }

        if (this.editor.gizmoToolbar != null)
        {
            this.editor.gizmoToolbar.onStatesLayoutChanged();
        }
    }

    public void applySidebarSizing()
    {
        if (this.editor.forms != null)
        {
            this.editor.forms.minW(160);
        }

        if (this.editor.rightSidebar != null)
        {
            this.editor.rightSidebar.minW(180);
        }

        this.updateStatesEditorLayout();
    }
}
