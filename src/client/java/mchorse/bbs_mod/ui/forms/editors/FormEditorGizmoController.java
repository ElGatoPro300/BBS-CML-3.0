package mchorse.bbs_mod.ui.forms.editors;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditorUtils;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Pair;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Viewport gizmo drag, bone/form picking, and origin/space resolution for {@link UIFormEditor}.
 */
public class FormEditorGizmoController
{
    private final UIFormEditor editor;

    public FormEditorGizmoController(UIFormEditor editor)
    {
        this.editor = editor;
    }

    public boolean clickViewport(UIContext context, StencilFormFramebuffer stencil)
    {
        if (this.editor.renderer.getGizmoInteraction().mouseClicked(context))
        {
            return true;
        }

        if (this.editor.statesEditor.isVisible() && this.editor.statesKeyframes.clickViewport(context, stencil))
        {
            return true;
        }
        else if (stencil.hasPicked() && context.mouseButton == 0)
        {
            Pair<Form, String> pair = stencil.getPicked();

            if (pair != null)
            {
                this.pickFormFromRenderer(pair);

                return true;
            }
        }

        return false;
    }

    public boolean startGizmo(UIContext context, int stencilIndex)
    {
        if (this.editor.statesEditor.isVisible())
        {
            return this.editor.statesKeyframes.startGizmo(context, stencilIndex);
        }

        UIPropTransform transform = this.isBodyPartGizmoMode()
            ? this.editor.bodyPartEditor.transform
            : (this.editor.editor == null ? null : this.editor.editor.getEditableTransform());
        GizmoDrag drag = this.buildGizmoDrag(transform, context.getTransition());

        return Gizmo.INSTANCE.start(stencilIndex, context.mouseX, context.mouseY, transform, drag);
    }

    public boolean isBodyPartGizmoMode()
    {
        UIForms.FormEntry current = this.editor.formsList.getCurrentFirst();

        return this.editor.outliner != null && this.editor.outliner.isBodyPartGizmo()
            && current != null && current.part != null && current.getForm() != null;
    }

    public GizmoDrag buildGizmoDrag(UIPropTransform transform, float transition)
    {
        if (transform == null || transform.getTransform() == null)
        {
            return null;
        }

        GizmoDrag drag = GizmoDrag.fromRenderedGizmo(this.editor.renderer.camera, this.editor.renderer.area);

        if (drag != null)
        {
            drag.setGlobalAxes(this.editor.renderer.getSceneAxes());
            drag.setJacobian(GizmoDrag.computeTranslateJacobian(
                transform.getTransform(),
                () ->
                {
                    Matrix4f origin = this.getOrigin(transition);

                    return origin == null ? new Vector3f() : this.editor.renderer.toSceneMatrix(origin).getTranslation(new Vector3f());
                }
            ));
            drag.setRotateAxes(GizmoDrag.computeRotateAxes(
                transform.getTransform(),
                () ->
                {
                    Matrix4f origin = this.getOriginMatrix(transition);

                    return origin == null ? new Matrix4f() : MatrixStackUtils.stripScale(this.editor.renderer.toSceneMatrix(origin));
                }
            ));
            drag.setAdditiveRotationBase(this.poseRotationBase(transform, transition));
            drag.setFrameAxes(
                this.editor.renderer.toSceneMatrix(this.getOriginMatrix(transition)),
                this.editor.renderer.toSceneMatrix(this.getParentOriginMatrix(transition))
            );
        }

        return drag;
    }

    private Vector3f poseRotationBase(UIPropTransform transform, float transition)
    {
        if (this.isBodyPartGizmoMode() || this.editor.statesEditor.isVisible() || this.editor.editor == null)
        {
            return null;
        }

        return this.editor.editor.poseRotationBase(transform, transition);
    }

    public GizmoDrag buildHotkeyDrag(UIPropTransform transform)
    {
        UIContext context = this.editor.getContext();

        return this.buildGizmoDrag(transform, context == null ? 0F : context.getTransition());
    }

    public void pickFormFromRenderer(Pair<Form, String> pair)
    {
        if (Window.isCtrlPressed() && !pair.b.isEmpty())
        {
            this.editor.bodyPartEditor.pickBone(pair);
        }
        else if (Window.isAltPressed())
        {
            UIReplaysEditorUtils.offerAdjacent(this.editor.getContext(), pair.a, pair.b, (bone) -> this.pickFormBone(pair.a, bone));
        }
        else if (Window.isShiftPressed())
        {
            UIReplaysEditorUtils.offerHierarchy(this.editor.getContext(), pair.a, pair.b, (bone) -> this.pickFormBone(pair.a, bone));
        }
        else
        {
            this.pickFormBone(pair.a, pair.b);
        }
    }

    private void pickFormBone(Form form, String bone)
    {
        this.editor.formsList.setCurrentForm(form);
        this.editor.pickForm(this.editor.formsList.getCurrentFirst());

        if (!bone.isEmpty())
        {
            this.editor.editor.pickBone(bone);
        }
    }

    public TransformSpace getGizmoSpace()
    {
        if (this.editor.statesEditor.isVisible())
        {
            return this.editor.statesKeyframes.getGizmoSpace();
        }

        if (this.isBodyPartGizmoMode())
        {
            return this.editor.bodyPartEditor.transform.getSpace();
        }

        return this.editor.editor == null ? TransformSpace.LOCAL : this.editor.editor.getGizmoSpace();
    }

    public Matrix4f getOrigin(float transition)
    {
        if (this.editor.statesEditor.isVisible())
        {
            return this.editor.statesKeyframes.getOrigin(transition);
        }

        if (this.isBodyPartGizmoMode())
        {
            return this.editor.editor == null ? null : this.editor.editor.getBodyPartGizmoOrigin(transition, this.editor.bodyPartEditor.transform.getSpace());
        }

        return this.editor.editor == null ? null : this.editor.editor.getOrigin(transition);
    }

    public Matrix4f getOriginMatrix(float transition)
    {
        if (this.editor.statesEditor.isVisible())
        {
            return this.editor.statesKeyframes.getOriginMatrix(transition);
        }

        if (this.isBodyPartGizmoMode())
        {
            return this.editor.editor == null ? null : this.editor.editor.getBodyPartGizmoOrigin(transition, TransformSpace.LOCAL);
        }

        return this.editor.editor == null ? null : this.editor.editor.getOriginMatrix(transition);
    }

    public Matrix4f getParentOriginMatrix(float transition)
    {
        if (this.editor.statesEditor.isVisible())
        {
            return this.editor.statesKeyframes.getParentOriginMatrix(transition);
        }

        if (this.isBodyPartGizmoMode())
        {
            return this.editor.editor == null ? null : this.editor.editor.getBodyPartGizmoOrigin(transition, TransformSpace.PARENT);
        }

        return this.editor.editor == null ? null : this.editor.editor.getParentOriginMatrix(transition);
    }
}
