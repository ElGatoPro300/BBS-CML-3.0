package mchorse.bbs_mod.ui.forms.editors;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformGestureHud;

/**
 * Keeps the hotkeys of what the gizmo moves while the panel with its fields is closed.
 */
public class UIGizmoHotkeys extends UIElement
{
    private final UIForm<?> form;

    public UIGizmoHotkeys(UIForm<?> form)
    {
        this.form = form;
    }

    /** What the gizmo moves, or {@code null} when its fields are in sight and take the keys themselves. */
    private UIPropTransform getHidden()
    {
        UIFormEditor editor = this.form.editor;

        if (editor == null || editor.statesEditor.isVisible())
        {
            return null;
        }

        UIPropTransform transform = editor.gizmo.getGizmoDragTransform();

        return transform == null || transform.getTransform() == null || transform.canBeSeen() ? null : transform;
    }

    /** The keys of a transform are also pressed with Ctrl or Alt held, and those belong to others here (Ctrl + C copies a body part). */
    private boolean takesKeys(UIPropTransform transform)
    {
        return transform.isEditing() || !Window.isCtrlPressed() && !Window.isAltPressed();
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        UIPropTransform transform = this.getHidden();

        if (transform != null && (transform.getGesture().keyPressed(context) || this.takesKeys(transform) && transform.keys().check(context, false)))
        {
            return true;
        }

        return super.subKeyPressed(context);
    }

    @Override
    public void render(UIContext context)
    {
        super.render(context);

        UIPropTransform transform = this.getHidden();

        if (transform != null)
        {
            transform.keys().add(context, false);
            TransformGestureHud.render(context, transform.getGesture(), this.area);
        }
    }
}
