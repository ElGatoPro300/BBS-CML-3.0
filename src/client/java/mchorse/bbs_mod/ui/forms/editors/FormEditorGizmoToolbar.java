package mchorse.bbs_mod.ui.forms.editors;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.ui.ValueFormEditorGizmoToolbar;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.controller.UIGizmoSizeContextMenu;
import mchorse.bbs_mod.ui.film.controller.UIGizmoThicknessContextMenu;
import mchorse.bbs_mod.ui.film.controller.UIGizmoTranslateSpeedContextMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.GizmoDrawMode;
import mchorse.bbs_mod.ui.utils.UIGizmoToolbar;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

import java.util.HashMap;
import java.util.Map;

/**
 * Form-editor gizmo mode strip (2.2 mount peeled out of {@link UIFormEditor}).
 * TARGET cycles FORM ↔ POSE like 2.2 ({@link FormEditorGizmoController.GizmoTarget});
 * outliner body-part gizmo remains a separate control.
 */
public class FormEditorGizmoToolbar
{
    private final UIFormEditor editor;
    private final UIElement root;
    private final Map<String, UIIcon> buttonMap = new HashMap<>();

    private final UIIcon targetBtn;
    private final UIIcon moveBtn;
    private final UIIcon scaleBtn;
    private final UIIcon rotateBtn;
    private final UIIcon combinedBtn;
    private final UIIcon topBtn;
    private final UIIcon sizeBtn;
    private final UIIcon thicknessBtn;
    private final UIIcon translateSpeedBtn;
    /** Only there while a path is edited, so it is not among the ones that can be ordered. */
    private final UIIcon pathBtn;

    public FormEditorGizmoToolbar(UIFormEditor editor)
    {
        this.editor = editor;

        this.targetBtn = new UIIcon(this::getTargetIcon, (b) ->
        {
            this.cycleTarget();
            UIUtils.playClick();
        });
        this.targetBtn.tooltip(UIKeys.FILM_GIZMO_TARGET, Direction.RIGHT);

        this.moveBtn = this.createModeButton(Icons.ALL_DIRECTIONS, GizmoDrawMode.TRANSLATE, UIKeys.FILM_GIZMO_MOVE);
        this.scaleBtn = this.createModeButton(Icons.SCALE, GizmoDrawMode.SCALE, UIKeys.FILM_GIZMO_SCALE);
        this.rotateBtn = this.createModeButton(Icons.ARC, GizmoDrawMode.ROTATE, UIKeys.FILM_GIZMO_ROTATE);
        this.combinedBtn = this.createModeButton(Icons.SHAPES, GizmoDrawMode.COMBINED, UIKeys.FILM_GIZMO_COMBINED);
        this.topBtn = this.createModeButton(Icons.SPHERE, GizmoDrawMode.TOP, UIKeys.FILM_GIZMO_TOP);

        this.sizeBtn = new UIIcon(Icons.MAXIMIZE, (b) ->
        {
            if (this.editor.getContext() != null)
            {
                this.editor.getContext().replaceContextMenu(new UIGizmoSizeContextMenu());
            }
        });
        this.sizeBtn.tooltip(UIKeys.FILM_GIZMO_SIZE, Direction.RIGHT);

        this.thicknessBtn = new UIIcon(Icons.LINE, (b) ->
        {
            if (this.editor.getContext() != null)
            {
                this.editor.getContext().replaceContextMenu(new UIGizmoThicknessContextMenu());
            }
        });
        this.thicknessBtn.tooltip(UIKeys.FILM_GIZMO_THICKNESS, Direction.RIGHT);

        this.translateSpeedBtn = new UIIcon(Icons.FORWARD, (b) ->
        {
            if (this.editor.getContext() != null)
            {
                this.editor.getContext().replaceContextMenu(new UIGizmoTranslateSpeedContextMenu());
            }
        });
        this.translateSpeedBtn.tooltip(UIKeys.FILM_GIZMO_TRANSLATE_SPEED, Direction.RIGHT);

        this.pathBtn = new UIIcon(Icons.EDIT, (b) -> this.editor.renderer.getPathTool().toggle());
        this.pathBtn.tooltip(UIKeys.FORMS_PATH_DRAW, Direction.RIGHT);

        this.buttonMap.put(ValueFormEditorGizmoToolbar.TARGET, this.targetBtn);
        this.buttonMap.put(ValueFormEditorGizmoToolbar.MOVE, this.moveBtn);
        this.buttonMap.put(ValueFormEditorGizmoToolbar.SCALE, this.scaleBtn);
        this.buttonMap.put(ValueFormEditorGizmoToolbar.ROTATE, this.rotateBtn);
        this.buttonMap.put(ValueFormEditorGizmoToolbar.COMBINED, this.combinedBtn);
        this.buttonMap.put(ValueFormEditorGizmoToolbar.TOP, this.topBtn);
        this.buttonMap.put(ValueFormEditorGizmoToolbar.SIZE, this.sizeBtn);
        this.buttonMap.put(ValueFormEditorGizmoToolbar.THICKNESS, this.thicknessBtn);
        this.buttonMap.put(ValueFormEditorGizmoToolbar.TRANSLATE_SPEED, this.translateSpeedBtn);

        this.root = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), 0xCC18191C);
                context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), 0xFF2A2B2F);

                FormEditorGizmoToolbar.this.refreshPathButton();
                FormEditorGizmoToolbar.this.refreshActiveStates();
                super.render(context);
            }

            @Override
            protected boolean subMouseClicked(UIContext context)
            {
                if (context.mouseButton == 1 && this.area.isInside(context))
                {
                    FormEditorGizmoToolbar.this.openCustomizer();
                    UIUtils.playClick();

                    return true;
                }

                return super.subMouseClicked(context);
            }
        };
        this.root.column(0).vertical().stretch().height(20);
        this.root.relative(this.editor.forms).x(1F, 8).y(8).w(20);

        this.rebuild();

        if (BBSSettings.editorFormGizmoToolbar != null)
        {
            BBSSettings.editorFormGizmoToolbar.postCallback((v, f) -> this.rebuild());
        }
    }

    public UIElement getRoot()
    {
        return this.root;
    }

    public void rebuild()
    {
        this.root.removeAll();

        if (BBSSettings.editorFormGizmoToolbar == null)
        {
            return;
        }

        for (String id : BBSSettings.editorFormGizmoToolbar.getVisibleOrder())
        {
            UIIcon button = this.buttonMap.get(id);

            if (button == null)
            {
                continue;
            }

            button.setVisible(true);
            this.root.add(button);
        }

        if (this.editor.renderer.getPathTool().isAvailable())
        {
            this.root.add(this.pathBtn);
        }

        this.updateLayout(this.isSpaceConstrained());
    }

    public void onStatesLayoutChanged()
    {
        this.updateLayout(this.isSpaceConstrained());
    }

    private boolean isSpaceConstrained()
    {
        if (this.editor.statesEditor == null || !this.editor.statesEditor.isVisible() || this.editor.area.h <= 0)
        {
            return false;
        }

        float vSize = BBSSettings.editorLayoutSettings.getStateEditorSizeV();
        int timelineH = (int) (this.editor.area.h * vSize);
        int viewportH = this.editor.area.h - timelineH;

        return viewportH < 260;
    }

    private void updateLayout(boolean twoColumns)
    {
        int count = this.root.getChildren().size();

        if (count == 0)
        {
            return;
        }

        this.root.post(null);

        if (twoColumns && count > 1)
        {
            int rows = (count + 1) / 2;

            this.root.grid(0).items(2).height(20);
            this.root.w(40);
            this.root.h(Math.max(20, rows * 20));
        }
        else
        {
            this.root.column(0).vertical().stretch().height(20);
            this.root.w(20);
            this.root.h(Math.max(20, count * 20));
        }

        this.root.relative(this.editor.forms).x(1F, 8).y(8);
        this.root.resize();
    }

    private void refreshPathButton()
    {
        if (this.editor.renderer.getPathTool().isAvailable() != this.pathBtn.hasParent())
        {
            this.rebuild();
        }

        this.pathBtn.active(this.editor.renderer.getPathTool().isActive());
    }

    private void refreshActiveStates()
    {
        GizmoDrawMode mode = Gizmo.INSTANCE.getMode();

        this.refreshTargetButton();
        this.moveBtn.active(mode == GizmoDrawMode.TRANSLATE);
        this.scaleBtn.active(mode == GizmoDrawMode.SCALE);
        this.rotateBtn.active(mode == GizmoDrawMode.ROTATE);
        this.combinedBtn.active(mode == GizmoDrawMode.COMBINED);
        this.topBtn.active(mode == GizmoDrawMode.TOP);
    }

    private void cycleTarget()
    {
        this.editor.gizmo.cycleGizmoTarget();
        this.refreshTargetButton();
    }

    private Icon getTargetIcon()
    {
        if (this.editor.gizmo.isGizmoTargetingFormTransform())
        {
            return Icons.GEAR;
        }

        return Icons.POSE;
    }

    private void refreshTargetButton()
    {
        this.editor.gizmo.syncTargetToEditor();

        IKey tooltip = this.editor.gizmo.isGizmoTargetingFormTransform()
            ? UIKeys.FILM_GIZMO_TRANSFORM
            : UIKeys.FILM_GIZMO_POSE;

        this.targetBtn.tooltip(tooltip, Direction.RIGHT);
        this.targetBtn.active(false);
        this.targetBtn.setEnabled(this.editor.gizmo.supportsPoseGizmoTarget());
    }

    private void openCustomizer()
    {
        if (this.editor.getContext() == null)
        {
            return;
        }

        UIOverlay.addOverlay(this.editor.getContext(), new UIFormEditorGizmoToolbarOverlayPanel(this::rebuild), 312, 114);
    }

    private UIIcon createModeButton(Icon icon, GizmoDrawMode mode, IKey tooltip)
    {
        return UIGizmoToolbar.modeButton(icon, mode, tooltip);
    }
}
