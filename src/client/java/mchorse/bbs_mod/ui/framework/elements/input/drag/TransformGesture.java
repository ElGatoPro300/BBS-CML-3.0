package mchorse.bbs_mod.ui.framework.elements.input.drag;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.MousePosition;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.film.views.SceneInteractionScope;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.ui.utils.GizmoDrawMode;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.ui.utils.keys.KeyAction;
import mchorse.bbs_mod.ui.windows.DetachedPanelMenu;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.Timer;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.Minecraft;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

/**
 * Transform edit session managing gesture state, ray/additive strategies, and input handling.
 */
public class TransformGesture implements DragContext
{
    private static final Vector3f ZERO_RING_VEC = new Vector3f();

    public interface Host
    {
        Transform getTransform();

        UIContext getContext();

        boolean canBeSeen();

        TransformSpace pickedSpace();

        boolean isModel();

        boolean isRotationConstrained();

        boolean isRotationChannelOnly();

        float additiveFactor(TransformOp op);

        Vector3f localTranslateVector(double factor, Axis axis);

        GizmoDrag freshHotkeyDrag();

        void refreshFields();

        void setT(Axis axis, double x, double y, double z);

        void setS(Axis axis, double x, double y, double z);

        void setR(Axis axis, double x, double y, double z);

        void setRQuat(Quaternionf quat);

        void endGesture();

        void gestureStopped();

        default String targetName()
        {
            return this.getClass().getSimpleName();
        }

        default String readoutPrefix()
        {
            return null;
        }
    }

    private final Host host;

    private boolean editing;
    private Axis axis = Axis.X;
    private Axis axis2;
    private final Transform cache = new Transform();
    private final Timer checker = new Timer(30);

    private GizmoDrag drag;
    private boolean hotkeyMode;

    private Axis axisWalkAxis;
    private boolean axisWalkPlane;
    private int axisWalkStep;

    private TransformSpace editSpace;
    private DragStrategy strategy;

    private final TransformNumericInput numeric = new TransformNumericInput();
    private final FineCursor fineCursor = new FineCursor();
    private final UIElement overlay = new AcceptRejectOverlay();
    /** The view of the editor and the window it is in, or {@code null} while no viewport told. */
    private Area view;
    private UIBaseMenu viewMenu;

    public TransformGesture(Host host)
    {
        this.host = host;
    }

    public void enableMode(TransformOp op)
    {
        /* 2.2 hybrid: first press that changes draw mode only switches handles; repeats cycle axes. */
        if (Gizmo.INSTANCE.setMode(GizmoDrawMode.fromTransformOp(op)))
        {
            /* Discard any in-progress preview — mode switches must not confirm values. */
            if (this.editing)
            {
                this.reject();
            }

            return;
        }

        /* Drop the previous step's preview before building the next drag basis.
         * Otherwise freshHotkeyDrag() bakes axes from the unconfirmed tilt (e.g. trackball
         * → X) and the next axis edit applies around the wrong frame. */
        if (this.editing)
        {
            this.restore();
            this.host.refreshFields();
        }

        GizmoDrag drag = this.host.freshHotkeyDrag();
        boolean ray = drag != null;
        HotkeyTarget target = this.nextHotkeyTarget(op, ray);

        if (target == HotkeyTarget.VIEW)
        {
            this.enableViewRotate(drag, true);
        }
        else if (target == HotkeyTarget.SPHERE)
        {
            this.enableSphereRotate(drag, true);
        }
        else if (target == HotkeyTarget.SCREEN)
        {
            this.enableScreenTranslate(drag, true);
        }
        else if (target == HotkeyTarget.ALL)
        {
            this.enableUniformScale(drag, true);
        }
        else
        {
            this.startEdit(op, target.axis, null, DragStrategyFactory.Variant.AXIS, drag, true);
        }
    }

    private HotkeyTarget currentHotkeyTarget(TransformOp op)
    {
        if (!this.editing || this.getOp() != op)
        {
            return null;
        }

        if (this.isViewRotate()) return HotkeyTarget.VIEW;
        if (this.isSphereRotate()) return HotkeyTarget.SPHERE;
        if (this.isScreenTranslate()) return HotkeyTarget.SCREEN;
        if (this.isScaleAll()) return HotkeyTarget.ALL;
        if (this.axis == Axis.Y) return HotkeyTarget.Y;
        if (this.axis == Axis.Z) return HotkeyTarget.Z;

        return HotkeyTarget.X;
    }

    private HotkeyTarget nextHotkeyTarget(TransformOp op, boolean ray)
    {
        return HotkeyTarget.next(op, ray, this.currentHotkeyTarget(op));
    }

    public void enableMode(TransformOp op, Axis axis)
    {
        this.enableMode(op, axis, null, null);
    }

    public void enableMode(TransformOp op, Axis axis, Axis axis2)
    {
        this.enableMode(op, axis, axis2, null);
    }

    public void enableMode(TransformOp op, Axis axis, Axis axis2, GizmoDrag drag)
    {
        this.startEdit(op, axis == null ? Axis.X : axis, axis2, DragStrategyFactory.Variant.AXIS, drag, axis == null);
    }

    public void enableSphereRotate(GizmoDrag drag)
    {
        this.enableSphereRotate(drag, false);
    }

    public void enableSphereRotate(GizmoDrag drag, boolean hotkeyMode)
    {
        if (BBSSettings.rotate3dSphereMode.get() == 1)
        {
            this.enableArcball(drag, hotkeyMode);
        }
        else
        {
            this.enableTrackball(drag, hotkeyMode);
        }
    }

    public void enableTrackball(GizmoDrag drag)
    {
        this.enableTrackball(drag, false);
    }

    public void enableTrackball(GizmoDrag drag, boolean hotkeyMode)
    {
        this.startEdit(TransformOp.ROTATE, null, null, DragStrategyFactory.Variant.TRACKBALL, drag, hotkeyMode);
    }

    public void enableArcball(GizmoDrag drag)
    {
        this.enableArcball(drag, false);
    }

    public void enableArcball(GizmoDrag drag, boolean hotkeyMode)
    {
        this.startEdit(TransformOp.ROTATE, null, null, DragStrategyFactory.Variant.ARCBALL, drag, hotkeyMode);
    }

    public void enableViewRotate(GizmoDrag drag)
    {
        this.enableViewRotate(drag, false);
    }

    public void enableViewRotate(GizmoDrag drag, boolean hotkeyMode)
    {
        this.startEdit(TransformOp.ROTATE, null, null, DragStrategyFactory.Variant.VIEW, drag, hotkeyMode);
    }

    public void enableUniformScale(GizmoDrag drag)
    {
        this.enableUniformScale(drag, false);
    }

    public void enableUniformScale(GizmoDrag drag, boolean hotkeyMode)
    {
        this.startEdit(TransformOp.SCALE, Axis.X, null, DragStrategyFactory.Variant.UNIFORM_SCALE, drag, hotkeyMode);
    }

    public void enableScreenTranslate(GizmoDrag drag)
    {
        this.enableScreenTranslate(drag, false);
    }

    public void enableScreenTranslate(GizmoDrag drag, boolean hotkeyMode)
    {
        this.startEdit(TransformOp.TRANSLATE, Axis.X, Axis.Y, DragStrategyFactory.Variant.SCREEN, drag, hotkeyMode);
    }

    private UIContext resolveEditContext()
    {
        SceneInteractionScope scope = SecondarySceneRenderer.get().getInteraction();

        if (scope != null)
        {
            return scope.context;
        }

        UIContext primary = SecondarySceneRenderer.get().getPrimaryEditingContext();

        return primary != null ? primary : this.host.getContext();
    }

    private void startEdit(TransformOp op, Axis axis, Axis axis2, DragStrategyFactory.Variant variant, GizmoDrag drag, boolean hotkeyMode)
    {
        UIContext context = this.resolveEditContext();

        if (context == null || this.host.getTransform() == null)
        {
            return;
        }

        this.numeric.clear();

        if (this.editing)
        {
            this.restore();
        }

        /* Hotkey steps must sample Jacobians/axes from the restored transform, not from
         * an unconfirmed preview left by the previous cycle step. */
        if (hotkeyMode)
        {
            GizmoDrag fresh = this.host.freshHotkeyDrag();

            if (fresh != null)
            {
                drag = fresh;
            }
        }

        this.editing = true;
        this.axis = axis;
        this.axis2 = axis2;
        this.hotkeyMode = hotkeyMode;
        this.drag = drag;

        this.editSpace = null;
        this.axisWalkAxis = null;
        this.axisWalkPlane = false;
        this.axisWalkStep = 0;

        this.cache.copy(this.host.getTransform());
        Gizmo.INSTANCE.trackGesture(this);

        this.strategy = DragStrategyFactory.create(this, op, axis, axis2, variant);
        this.strategy.begin(context.globalX(context.mouseX), context.globalY(context.mouseY));

        if (!this.overlay.hasParent())
        {
            context.menu.overlay.add(this.overlay);
        }
    }

    public void setAxis(Axis axis)
    {
        boolean plane = Window.isShiftPressed();
        boolean same = this.editing && axis == this.axisWalkAxis && plane == this.axisWalkPlane;
        int step = same ? this.axisWalkStep + 1 : 0;
        List<TransformSpace> spaces = AxisSpaceCycle.spaces(this.getOp(), this.host.pickedSpace());

        if (step >= spaces.size())
        {
            if (this.releaseConstraint())
            {
                return;
            }

            step = 0;
        }

        this.axisWalkAxis = axis;
        this.axisWalkPlane = plane;
        this.axisWalkStep = step;
        this.editSpace = spaces.get(step);

        if (plane)
        {
            switch (axis)
            {
                case X:
                    this.axis = Axis.Y;
                    this.axis2 = Axis.Z;
                    break;
                case Y:
                    this.axis = Axis.Z;
                    this.axis2 = Axis.X;
                    break;
                case Z:
                    this.axis = Axis.X;
                    this.axis2 = Axis.Y;
                    break;
            }
        }
        else
        {
            this.axis = axis;
            this.axis2 = null;
        }

        if (!this.editing)
        {
            return;
        }

        this.rebuildConstrainedGesture();
    }

    private void rebuildConstrainedGesture()
    {
        TransformOp op = this.getOp();

        this.restore();

        UIContext context = this.resolveEditContext();

        if (context != null && op != null)
        {
            this.strategy = DragStrategyFactory.create(this, op, this.axis, this.axis2, DragStrategyFactory.Variant.AXIS);
            this.strategy.begin(context.globalX(context.mouseX), context.globalY(context.mouseY));
        }

        if (this.numeric.isActive())
        {
            this.applyNumericInput();
        }
    }

    private boolean releaseConstraint()
    {
        TransformOp op = this.getOp();

        if (op == null)
        {
            return false;
        }

        if (op == TransformOp.SCALE)
        {
            this.enableUniformScale(this.drag, this.hotkeyMode);

            return true;
        }

        if (this.drag == null)
        {
            return false;
        }

        if (op == TransformOp.TRANSLATE)
        {
            this.enableScreenTranslate(this.drag, this.hotkeyMode);
        }
        else
        {
            this.enableViewRotate(this.drag, this.hotkeyMode);
        }

        return true;
    }

    public void clearWalk()
    {
        this.editSpace = null;
        this.axisWalkAxis = null;
        this.axisWalkStep = 0;
    }

    private void restore()
    {
        Transform live = this.host.getTransform();

        if (live == null)
        {
            return;
        }

        this.host.setT(null, this.cache.translate.x, this.cache.translate.y, this.cache.translate.z);
        this.host.setS(null, this.cache.scale.x, this.cache.scale.y, this.cache.scale.z);

        if (this.cache.rotationMode == Transform.RotationMode.QUATERNION)
        {
            this.host.setRQuat(new Quaternionf(this.cache.quat));
        }
        else
        {
            /* Preview paths may have forced QUATERNION via setRQuat; put Euler back so
             * setR writes rotate[] instead of baking degrees into quat only. */
            live.rotationMode = Transform.RotationMode.EULER;
            live.quat.set(this.cache.quat);
            this.host.setR(null, MathUtils.toDeg(this.cache.rotate.x), MathUtils.toDeg(this.cache.rotate.y), MathUtils.toDeg(this.cache.rotate.z));
        }
    }

    private void disable()
    {
        this.editing = false;
        this.axis2 = null;
        this.hotkeyMode = false;
        this.editSpace = null;
        this.axisWalkAxis = null;
        this.axisWalkStep = 0;
        this.strategy = null;
        this.drag = null;
        this.fineCursor.forget();
        this.numeric.clear();
        this.view = null;

        this.host.gestureStopped();

        Gizmo.INSTANCE.clearTrackedGesture(this);

        if (this.overlay.hasParent())
        {
            this.overlay.removeFromParent();
        }
    }

    public void stopEditing()
    {
        this.disable();
    }

    public void accept()
    {
        this.disable();
        this.host.refreshFields();
        this.host.endGesture();
    }

    public void reject()
    {
        if (this.host.getTransform() == null)
        {
            this.disable();

            return;
        }

        this.restore();
        this.disable();
        this.host.refreshFields();
    }

    public boolean scroll(UIContext context)
    {
        return this.editing && this.host.getTransform() != null && this.strategy != null && this.strategy.scroll(context);
    }

    public boolean keyPressed(UIContext context)
    {
        if (!this.editing)
        {
            return false;
        }

        if (context.isPressed(InputCodes.KEY_ENTER))
        {
            this.accept();

            return true;
        }
        else if (context.isPressed(InputCodes.KEY_ESCAPE))
        {
            this.reject();

            return true;
        }

        return this.handleNumericInputKey(context);
    }

    private boolean acceptsNumericInput()
    {
        return this.editing && this.hotkeyMode && this.host.getTransform() != null
            && this.strategy != null && this.strategy.acceptsNumeric();
    }

    private boolean handleNumericInputKey(UIContext context)
    {
        if (!this.acceptsNumericInput())
        {
            return false;
        }

        KeyAction action = context.getKeyAction();

        if (action != KeyAction.PRESSED && action != KeyAction.REPEAT)
        {
            return false;
        }

        int key = context.getKeyCode();

        if (this.numeric.isActive() && this.strategy.handleNumericAxisKey(key))
        {
            this.applyNumericInput();

            return true;
        }

        switch (this.numeric.feedKey(key))
        {
            case EMPTIED:
                this.stopNumericInput(context);

                return true;

            case CHANGED:
                this.applyNumericInput();

                return true;

            case CONSUMED:
                return true;

            default:
                return false;
        }
    }

    private void stopNumericInput(UIContext context)
    {
        this.numeric.clear();
        this.restore();

        int mx = context.globalX(context.mouseX);
        int my = context.globalY(context.mouseY);

        this.fineCursor.reset(mx, my);

        if (this.strategy != null)
        {
            this.strategy.begin(mx, my);
        }

        this.host.refreshFields();
    }

    private void applyNumericInput()
    {
        if (this.host.getTransform() == null || this.strategy == null)
        {
            return;
        }

        this.strategy.applyNumeric(this.numeric.value());
        this.host.refreshFields();
    }

    private void updateDrag(UIContext context)
    {
        /* Convert to global screen coordinates to avoid scroll-view shift corruption */
        int mx = context.globalX(context.mouseX);
        int my = context.globalY(context.mouseY);

        this.fineCursor.update(mx, my);

        if (!(context.menu instanceof DetachedPanelMenu))
        {
            Minecraft mc = Minecraft.getInstance();
            int w = mc.getWindow().getScreenWidth();

            double rawX = Window.getCursorX();
            double fx = Math.ceil(w / (double) context.menu.width);
            int border = 5;
            int borderPadding = border + 1;

            if (rawX <= border || rawX >= w - border)
            {
                int wrapX;

                if (rawX <= border)
                {
                    Window.moveCursor(w - borderPadding, (int) MousePosition.y());
                    wrapX = context.menu.width - (int) (borderPadding / fx);
                }
                else
                {
                    Window.moveCursor(borderPadding, (int) MousePosition.y());
                    wrapX = (int) (borderPadding / fx);
                }

                this.checker.mark();
                this.fineCursor.reset(wrapX, my);

                if (this.strategy != null)
                {
                    this.strategy.begin(wrapX, my);
                }

                return;
            }
        }

        if (this.strategy != null)
        {
            if (this.strategy.usesFineCursor())
            {
                this.strategy.update(this.fineCursor.x(mx), this.fineCursor.y(my));
            }
            else
            {
                this.strategy.update(mx, my);
            }

            this.strategy.logDrag();
        }

        this.host.refreshFields();
    }

    public void pump(UIContext context)
    {
        SecondarySceneRenderer renderer = SecondarySceneRenderer.get();
        UIContext primary = renderer.getPrimaryEditingContext();

        if ((renderer.isEditingSecondary() && renderer.getInteraction() == null)
            || (primary != null && context != primary))
        {
            return;
        }

        if (this.editing && !this.numeric.isActive() && this.checker.isTime())
        {
            this.updateDrag(context);
        }
    }

    public void pumpIfHidden(UIContext context)
    {
        if (!this.host.canBeSeen())
        {
            this.pump(context);
        }
    }

    /** Tells where the message of what is being edited goes: each viewport does, for the time it lasts. */
    public void showIn(UIContext context, Area view)
    {
        this.view = view;
        this.viewMenu = context.menu;
    }

    public boolean isEditing()
    {
        return this.editing;
    }

    public Axis getAxis()
    {
        return this.axis;
    }

    public Axis getAxis2()
    {
        return this.axis2;
    }

    public TransformOp getOp()
    {
        return this.strategy == null ? null : this.strategy.op();
    }

    public DragStrategy getStrategy()
    {
        return this.strategy;
    }

    public boolean isHotkeyMode()
    {
        return this.hotkeyMode;
    }

    public boolean isSphereRotate()
    {
        return this.strategy != null && this.strategy.isSphere();
    }

    public boolean isViewRotate()
    {
        return this.strategy != null && this.strategy.isView();
    }

    public boolean isScreenTranslate()
    {
        return this.strategy != null && this.strategy.isScreenTranslate();
    }

    public boolean isScaleAll()
    {
        return this.strategy != null && this.strategy.isScaleAll();
    }

    public Vector3f getInitialDragRingVec()
    {
        Vector3f vec = this.strategy == null ? null : this.strategy.initialRingVec();

        return vec == null ? ZERO_RING_VEC : vec;
    }

    public float getAccumulatedRotateDeg()
    {
        return this.strategy == null ? 0F : this.strategy.accumulatedRotateDeg();
    }

    public String getReadout()
    {
        if (!this.editing || this.host.getTransform() == null || this.strategy == null)
        {
            return null;
        }

        String readout = this.strategy.readout();
        String prefix = readout == null ? null : this.host.readoutPrefix();

        return prefix == null ? readout : prefix + readout;
    }

    public int getDebugLineStencilIndex()
    {
        if (!this.editing || this.isScreenTranslate() || this.isScaleAll())
        {
            return -1;
        }

        if (this.axis2 != null)
        {
            if ((this.axis == Axis.X && this.axis2 == Axis.Z) || (this.axis == Axis.Z && this.axis2 == Axis.X))
            {
                return Gizmo.STENCIL_XZ;
            }

            if ((this.axis == Axis.X && this.axis2 == Axis.Y) || (this.axis == Axis.Y && this.axis2 == Axis.X))
            {
                return Gizmo.STENCIL_XY;
            }

            if ((this.axis == Axis.Z && this.axis2 == Axis.Y) || (this.axis == Axis.Y && this.axis2 == Axis.Z))
            {
                return Gizmo.STENCIL_ZY;
            }
        }

        if (this.axis == Axis.X) return Gizmo.STENCIL_X;
        if (this.axis == Axis.Y) return Gizmo.STENCIL_Y;
        if (this.axis == Axis.Z) return Gizmo.STENCIL_Z;

        return -1;
    }

    public boolean isNumericActive()
    {
        return this.numeric.isActive();
    }

    public String numericDisplay()
    {
        return this.numeric.display();
    }

    @Override
    public Transform transform()
    {
        return this.host.getTransform();
    }

    @Override
    public Transform cache()
    {
        return this.cache;
    }

    @Override
    public GizmoDrag drag()
    {
        return this.drag;
    }

    @Override
    public void setDrag(GizmoDrag drag)
    {
        this.drag = drag;
    }

    @Override
    public GizmoDrag freshHotkeyDrag()
    {
        return this.host.freshHotkeyDrag();
    }

    @Override
    public TransformSpace space()
    {
        return this.editing && this.editSpace != null ? this.editSpace : this.host.pickedSpace();
    }

    @Override
    public boolean isModel()
    {
        return this.host.isModel();
    }

    @Override
    public boolean rotationConstrained()
    {
        return this.host.isRotationConstrained();
    }

    @Override
    public boolean rotationChannelOnly()
    {
        return this.host.isRotationChannelOnly();
    }

    @Override
    public String targetName()
    {
        return this.host.targetName();
    }

    @Override
    public boolean shouldSnap(TransformOp op)
    {
        return this.editing && this.getOp() == op && Window.isCtrlPressed() && !this.numeric.isActive();
    }

    @Override
    public float additiveFactor(TransformOp op)
    {
        return this.host.additiveFactor(op);
    }

    @Override
    public Vector3f localTranslateVector(double factor, Axis axis)
    {
        return this.host.localTranslateVector(factor, axis);
    }

    @Override
    public float sphereWorldRadius()
    {
        return Gizmo.INSTANCE.getSphereWorldRadius();
    }

    @Override
    public void refreshFields()
    {
        this.host.refreshFields();
    }

    @Override
    public void writeTranslate(float x, float y, float z)
    {
        this.host.setT(null, x, y, z);
    }

    @Override
    public void writeScale(float x, float y, float z)
    {
        this.host.setS(null, x, y, z);
    }

    @Override
    public void writeRotateDeg(float xDeg, float yDeg, float zDeg)
    {
        this.host.setR(null, xDeg, yDeg, zDeg);
    }

    @Override
    public void writeRotationQuat(Quaternionf quat)
    {
        this.host.setRQuat(quat);
    }

    /** Over everything in the window while something is edited: it takes the clicks that end it, and shows what it is. */
    private class AcceptRejectOverlay extends UIElement
    {
        private AcceptRejectOverlay()
        {
            /* It has no size, as it takes the clicks of the whole window */
            this.culled = false;
        }

        @Override
        protected boolean subMouseClicked(UIContext context)
        {
            if (TransformGesture.this.editing)
            {
                if (context.mouseButton == 0)
                {
                    TransformGesture.this.accept();

                    return true;
                }
                else if (context.mouseButton == 1)
                {
                    TransformGesture.this.reject();

                    return true;
                }
            }

            return super.subMouseClicked(context);
        }

        @Override
        protected boolean subMouseScrolled(UIContext context)
        {
            if (TransformGesture.this.scroll(context))
            {
                return true;
            }

            UITrackpad.updateAmplifier(context);

            return true;
        }

        @Override
        public void render(UIContext context)
        {
            super.render(context);

            Area view = TransformGesture.this.view;

            TransformGestureHud.render(context, TransformGesture.this, view == null || TransformGesture.this.viewMenu != context.menu ? context.menu.viewport : view);
        }
    }
}
