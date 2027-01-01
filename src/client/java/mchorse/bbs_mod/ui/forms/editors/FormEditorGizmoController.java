package mchorse.bbs_mod.ui.forms.editors;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditorUtils;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.ui.utils.GizmoViewport;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.StringUtils;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Viewport gizmo drag, bone/form picking, and origin/space resolution for {@link UIFormEditor}.
 * TARGET state mirrors 2.2 {@code GizmoTarget}: FORM ↔ POSE (body-part gizmo stays a separate outliner flag).
 */
public class FormEditorGizmoController
{
    public enum GizmoTarget
    {
        POSE, FORM
    }

    private final UIFormEditor editor;
    private GizmoTarget gizmoTarget = GizmoTarget.POSE;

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
            this.grab(context, stencil.getPicked());

            return true;
        }
        else if (stencil.hasPicked() && context.mouseButton == 0)
        {
            Pair<Form, String> pair = stencil.getPicked();

            /* Handle ids are Pair(null, name) in the stencil map — never treat as a form pick. */
            if (pair != null && pair.a != null)
            {
                this.pickFormFromRenderer(pair);
                this.grab(context, pair);

                return true;
            }
        }

        return false;
    }

    private void grab(UIContext context, Pair<Form, String> pair)
    {
        if (pair != null)
        {
            this.editor.renderer.getGizmoInteraction().grab(context, pair.a, pair.b);
        }
    }

    public GizmoViewport.Grip getGrip(Form form, String bone)
    {
        if (this.editor.statesEditor.isVisible())
        {
            Pair<String, TransformSpace> current = this.editor.statesKeyframes.getBone();

            return current == null ? GizmoViewport.Grip.NONE
                : current.a.equals(StringUtils.combinePaths(FormUtils.getPath(form), bone)) ? GizmoViewport.Grip.CURRENT : GizmoViewport.Grip.OTHER;
        }

        if (this.editor.editor == null || this.isBodyPartGizmoMode() || this.isGizmoTargetingFormTransform())
        {
            return GizmoViewport.Grip.NONE;
        }

        return this.editor.editor.form == form && this.editor.editor.getBoneSelection().get().equals(bone) ? GizmoViewport.Grip.CURRENT : GizmoViewport.Grip.OTHER;
    }

    public boolean startGizmo(UIContext context, int stencilIndex)
    {
        if (this.editor.statesEditor.isVisible())
        {
            return this.editor.statesKeyframes.startGizmo(context, stencilIndex);
        }

        UIPropTransform transform = this.getGizmoDragTransform();
        GizmoDrag drag = this.buildGizmoDrag(transform, context.getTransition());

        return Gizmo.INSTANCE.start(stencilIndex, context.mouseX, context.mouseY, transform, drag);
    }

    /**
     * Which transform the gizmo should drag: body-part when that outliner mode is on,
     * the form's general transform when TARGET is FORM, otherwise the pose/bone transform.
     */
    public UIPropTransform getGizmoDragTransform()
    {
        if (this.isBodyPartGizmoMode())
        {
            return this.editor.bodyPartEditor.transform;
        }

        if (this.gizmoTarget == GizmoTarget.FORM && this.editor.editor != null)
        {
            return this.editor.editor.getEditableTransform();
        }

        if (this.supportsPoseGizmoTarget())
        {
            return this.editor.editor.getPoseGizmoTransform();
        }

        if (this.editor.editor == null || this.editor.editor.generalPanel == null)
        {
            return null;
        }

        return this.editor.editor.generalPanel.transform;
    }

    public boolean isBodyPartGizmoMode()
    {
        UIForms.FormEntry current = this.editor.formsList.getCurrentFirst();

        return this.editor.outliner != null && this.editor.outliner.isBodyPartGizmo()
            && current != null && current.part != null && current.getForm() != null;
    }

    public boolean isGizmoTargetingFormTransform()
    {
        return this.gizmoTarget == GizmoTarget.FORM;
    }

    public GizmoTarget getGizmoTarget()
    {
        return this.gizmoTarget;
    }

    public boolean supportsPoseGizmoTarget()
    {
        return this.editor.editor != null && this.editor.editor.getPoseGizmoTransform() != null;
    }

    public void cycleGizmoTarget()
    {
        if (!this.supportsPoseGizmoTarget())
        {
            return;
        }

        this.setGizmoTarget(this.gizmoTarget == GizmoTarget.POSE ? GizmoTarget.FORM : GizmoTarget.POSE);
    }

    public void setGizmoTarget(GizmoTarget target)
    {
        if (target == GizmoTarget.POSE && !this.supportsPoseGizmoTarget())
        {
            return;
        }

        this.gizmoTarget = target;

        if (target == GizmoTarget.FORM)
        {
            this.enableFormTransformGizmoFromGeneralPanel();
        }
    }

    /** Enables the toolbar form-transform target and wires it to the form transform (General need not be open). */
    public void enableFormTransformGizmoFromGeneralPanel()
    {
        this.gizmoTarget = GizmoTarget.FORM;

        if (this.editor.editor != null && this.editor.editor.generalPanel != null && this.editor.editor.form != null)
        {
            this.editor.editor.generalPanel.transform.setTransform(this.editor.editor.form.transform.get());
        }
    }

    /** Turns off the toolbar form-transform target (e.g. when Pose panel is selected). */
    public void disableFormTransformGizmo()
    {
        if (this.gizmoTarget == GizmoTarget.FORM)
        {
            this.gizmoTarget = this.supportsPoseGizmoTarget() ? GizmoTarget.POSE : GizmoTarget.FORM;
        }
    }

    /** Clamp TARGET after the active form editor changes (forms without a pose editor cannot stay on POSE). */
    public void syncTargetToEditor()
    {
        if (this.gizmoTarget == GizmoTarget.POSE && !this.supportsPoseGizmoTarget())
        {
            this.gizmoTarget = GizmoTarget.FORM;
        }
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
            Matrix4f posed = new Matrix4f();

            drag.setGlobalAxes(this.editor.renderer.getSceneAxes());
            this.editor.renderer.measurePose(() ->
            {
                this.measure(drag, transform, transition);

                Matrix4f frame = this.editor.renderer.toSceneMatrix(this.getParentOriginMatrix(transition));

                if (frame != null)
                {
                    posed.set(frame);
                }
            });
            drag.turnToDrawn(this.editor.renderer.toSceneMatrix(this.getParentOriginMatrix(transition)), posed);
            drag.setAdditiveRotationBase(this.poseRotationBase(transform, transition));
            drag.setFrameAxes(
                this.editor.renderer.toSceneMatrix(this.getOriginMatrix(transition)),
                this.editor.renderer.toSceneMatrix(this.getParentOriginMatrix(transition))
            );
        }

        return drag;
    }

    /** What the changes of a transform do to the place and the turn of what it edits. */
    private void measure(GizmoDrag drag, UIPropTransform transform, float transition)
    {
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
    }

    private Vector3f poseRotationBase(UIPropTransform transform, float transition)
    {
        if (this.isBodyPartGizmoMode() || this.isGizmoTargetingFormTransform() || this.editor.statesEditor.isVisible() || this.editor.editor == null)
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
        UIForm<?> current = this.editor.editor;

        if (current == null || current.form != form)
        {
            Class<?> panel = current == null || current.view == current.defaultPanel ? null : current.view.getClass();

            this.editor.formsList.setCurrentForm(form);
            this.editor.pickForm(this.editor.formsList.getCurrentFirst());

            if (panel != null)
            {
                this.editor.editor.openPanel(panel);
            }
        }

        if (!bone.isEmpty())
        {
            if (this.supportsPoseGizmoTarget())
            {
                this.setGizmoTarget(GizmoTarget.POSE);
            }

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

        if (this.isGizmoTargetingFormTransform())
        {
            return this.formTransformSpace();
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

        if (this.isGizmoTargetingFormTransform())
        {
            return this.formTransformOrigin(transition, this.formTransformSpace());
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

        if (this.isGizmoTargetingFormTransform())
        {
            return this.formTransformOrigin(transition, TransformSpace.LOCAL);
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

        if (this.isGizmoTargetingFormTransform())
        {
            return this.formTransformOrigin(transition, TransformSpace.PARENT);
        }

        return this.editor.editor == null ? null : this.editor.editor.getParentOriginMatrix(transition);
    }

    private TransformSpace formTransformSpace()
    {
        if (this.editor.editor != null && this.editor.editor.generalPanel != null)
        {
            return this.editor.editor.generalPanel.transform.getSpace();
        }

        return TransformSpace.LOCAL;
    }

    private Matrix4f formTransformOrigin(float transition, TransformSpace space)
    {
        if (this.editor.editor == null)
        {
            return null;
        }

        /* Form-transform gizmo sits on the form root pivot, not a pose bone (2.2 FORM target). */
        return this.editor.editor.getBodyPartGizmoOrigin(transition, space);
    }
}
