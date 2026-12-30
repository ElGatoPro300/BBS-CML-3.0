package mchorse.bbs_mod.ui.framework.elements.input;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.bend.BoneBend;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.IValueNotifier;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIChoiceButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragEndEvent;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformGesture;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformGestureHud;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformOp;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.ui.utils.GizmoDrawMode;
import mchorse.bbs_mod.ui.utils.GizmoTranslateSpeed;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Transform editor driving gizmo and hotkey edits via {@link TransformGesture}.
 */
public class UIPropTransform extends UITransform implements TransformGesture.Host
{
    private Transform transform;
    private Runnable preCallback;
    private Runnable postCallback;
    private Runnable endCallback;

    private final Transform filled = new Transform();
    /* The transform the fields were last filled from: another bone with equal values still has to refill them */
    private Transform filledSource;
    private boolean hasFilled;

    private boolean model;

    private UIChoiceButton<TransformSpace> spacePicker;
    private UIElement spaceRow;
    private UIPropTransform spaceSource;
    private UIElement stand;

    private UITrackpad qw;
    private UITrackpad qx;
    private UITrackpad qy;
    private UITrackpad qz;
    private boolean quatFields;

    private Supplier<GizmoDrag> hotkeyDragSupplier;
    private Supplier<Boolean> rotationConstrainedSupplier;

    private final TransformGesture gesture = new TransformGesture(this);

    private int rows = 5;
    private boolean uniformScaleSync = true;
    public final UISecondaryRotation secondaryRotation;
    private final UIBendRow bend;

    public UIPropTransform()
    {
        this.secondaryRotation = new UISecondaryRotation(this);
        this.bend = new UIBendRow(this);
        this.buildQuaternionFields();

        this.context((menu) ->
        {
            if (this.transform != null)
            {
                boolean quat = this.transform.rotationMode == Transform.RotationMode.QUATERNION;

                menu.action(
                    Icons.CONVERT,
                    quat ? UIKeys.TRANSFORMS_CONTEXT_MODE_EULER : UIKeys.TRANSFORMS_CONTEXT_MODE_QUATERNION,
                    this::toggleRotationMode
                );
            }
        });

        this.iconR.callback = (b) -> this.toggleRotationMode();
        this.iconR.highlight(() -> this.transform != null && this.transform.rotationMode == Transform.RotationMode.QUATERNION, Direction.LEFT);
        this.iconR.tooltip(UIKeys.TRANSFORMS_ROTATION_MODE_TOOLTIP);
        this.iconR.setEnabled(true);

        this.spacePicker = new UIChoiceButton<>(TransformSpace.DISPLAY_ORDER, (space) -> space.icon, (space) -> space.label)
            .unavailable((space) -> space.implemented, (space) -> UIKeys.TRANSFORMS_SPACE_WIP.format(space.label))
            .callback(this::pickSpace)
            .setValue(TransformSpace.load());
        this.spacePicker.tooltip(UIKeys.TRANSFORMS_SPACE_TOOLTIP);
        this.spaceRow = UI.labelRow(UIKeys.TRANSFORMS_SPACE_TITLE, this.spacePicker);
        this.prepend(this.spaceRow);
        this.applyRows();

        if (this.isPivotLocked())
        {
            this.noPivot();
        }

        for (UITrackpad field : new UITrackpad[]{this.tx, this.ty, this.tz, this.sx, this.sy, this.sz, this.rx, this.ry, this.rz, this.px, this.py, this.pz, this.qw, this.qx, this.qy, this.qz})
        {
            field.getEvents().register(UITrackpadDragEndEvent.class, (e) -> this.endGesture());
        }

        for (UITrackpad field : new UITrackpad[]{this.sx, this.sy, this.sz})
        {
            field.getEvents().register(UITrackpadDragEndEvent.class, (e) -> this.syncUniformScaleRow());
        }

        this.noCulling();
    }

    private void buildQuaternionFields()
    {
        IKey raw = IKey.constant("%s (%s)");

        this.qw = new UITrackpad((v) -> this.setQuatFromFields()).onlyNumbers().values(0.01D);
        this.qw.tooltip(raw.format(UIKeys.TRANSFORMS_ROTATION_QUATERNION, IKey.constant("W")));
        this.qw.textbox.setColor(Colors.LIGHTEST_GRAY);
        this.qx = new UITrackpad((v) -> this.setQuatFromFields()).onlyNumbers().values(0.01D);
        this.qx.tooltip(raw.format(UIKeys.TRANSFORMS_ROTATION_QUATERNION, UIKeys.GENERAL_X));
        this.qx.textbox.setColor(Colors.RED);
        this.qy = new UITrackpad((v) -> this.setQuatFromFields()).onlyNumbers().values(0.01D);
        this.qy.tooltip(raw.format(UIKeys.TRANSFORMS_ROTATION_QUATERNION, UIKeys.GENERAL_Y));
        this.qy.textbox.setColor(Colors.GREEN);
        this.qz = new UITrackpad((v) -> this.setQuatFromFields()).onlyNumbers().values(0.01D);
        this.qz.tooltip(raw.format(UIKeys.TRANSFORMS_ROTATION_QUATERNION, UIKeys.GENERAL_Z));
        this.qz.textbox.setColor(Colors.BLUE);
    }

    public UIPropTransform callbacks(Supplier<IValueNotifier> notifier)
    {
        return this.callbacks(
            () -> notifier.get().preNotify(),
            () -> notifier.get().postNotify(),
            () -> notifier.get().preNotify(IValueListener.FLAG_UNMERGEABLE)
        );
    }

    public UIPropTransform callbacks(Runnable pre, Runnable post)
    {
        return this.callbacks(pre, post, null);
    }

    public UIPropTransform callbacks(Runnable pre, Runnable post, Runnable end)
    {
        this.preCallback = pre;
        this.postCallback = post;
        this.endCallback = end;

        return this;
    }

    public void preCallback()
    {
        if (this.preCallback != null) this.preCallback.run();
    }

    public void postCallback()
    {
        if (this.postCallback != null) this.postCallback.run();
    }

    @Override
    public void endGesture()
    {
        if (this.endCallback != null) this.endCallback.run();
    }

    public void setModel()
    {
        this.model = true;
    }

    private void applyRows()
    {
        this.h(this.rows * UIConstants.CONTROL_HEIGHT);
    }

    public UIPropTransform noScale()
    {
        this.scaleRow.setVisible(false);
        this.rows -= 1;
        this.applyRows();

        return this;
    }

    public UIPropTransform noPivot()
    {
        this.pivotRow.setVisible(false);
        this.rows -= 1;
        this.applyRows();

        return this;
    }

    public UIPropTransform noUniformScale()
    {
        this.uniformScaleSync = false;

        return this;
    }

    public UIElement addRow(UIIcon icon, UITrackpad x, UITrackpad y, UITrackpad z)
    {
        icon.wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);

        UIElement row = UI.row(2, 0, UIConstants.CONTROL_HEIGHT, icon, x, y, z);

        this.add(row);
        this.rows += 1;
        this.applyRows();

        return row;
    }

    @Override
    public boolean isModel()
    {
        return this.model;
    }

    public UIPropTransform hotkeyDrag(Supplier<GizmoDrag> supplier)
    {
        this.hotkeyDragSupplier = supplier;

        return this;
    }

    @Override
    public GizmoDrag freshHotkeyDrag()
    {
        return this.hotkeyDragSupplier == null ? null : this.hotkeyDragSupplier.get();
    }

    public UIPropTransform rotationConstrained(Supplier<Boolean> supplier)
    {
        this.rotationConstrainedSupplier = supplier;

        return this;
    }

    @Override
    public boolean isRotationConstrained()
    {
        return this.rotationConstrainedSupplier != null && Boolean.TRUE.equals(this.rotationConstrainedSupplier.get());
    }

    @Override
    public boolean isRotationChannelOnly()
    {
        return false;
    }

    public boolean isLocal()
    {
        return this.getSpace() == TransformSpace.LOCAL;
    }

    /** Picks the space the edits of this editor and of the gizmo that drives it are made in, as the picker would. */
    public void setSpace(TransformSpace space)
    {
        this.spacePicker.setValue(space);
        this.pickSpace(space);
    }

    private void pickSpace(TransformSpace space)
    {
        this.gesture.clearWalk();
        space.remember();
    }

    @Override
    public TransformSpace pickedSpace()
    {
        return this.spaceSource != null ? this.spaceSource.pickedSpace() : this.spacePicker.getValue();
    }

    public void shareSpace(UIPropTransform source)
    {
        this.spaceSource = source == this ? null : source;
        this.setRowVisible(this.spaceRow, this.spaceSource == null);
    }

    public void setRowVisible(UIElement row, boolean visible)
    {
        if (row.isVisible() == visible)
        {
            return;
        }

        row.setVisible(visible);
        this.rows += visible ? 1 : -1;
        this.applyRows();
    }

    public void setRotationVisible(boolean visible)
    {
        this.setRowVisible(this.rotateRow, visible);
        this.syncSecondaryVisibility();
    }

    public void setPivotVisible(boolean visible)
    {
        this.setRowVisible(this.pivotRow, visible);
    }

    /** Shows the bend with the axes of the joint of the bone that is edited, or hides it for {@code null}. */
    public void setBendJoint(BoneBend joint)
    {
        if (!this.bend.setJoint(joint))
        {
            return;
        }

        this.setRowVisible(this.bend, this.bend.hasAngles());
        this.bend.removeFromParent();

        if (this.bend.isVisible())
        {
            this.add(this.bend);
        }

        UIElement container = this.getParentContainer();

        if (container != null)
        {
            container.resize();
        }
    }

    public TransformSpace getSpace()
    {
        return this.gesture.space();
    }

    public TransformGesture getGesture()
    {
        return this.gesture;
    }

    @Override
    protected Transform getEditedTransform()
    {
        return this.transform;
    }

    public UIPropTransform barBackground()
    {
        return this;
    }

    @Override
    public Vector3f localTranslateVector(double factor, Axis axis)
    {
        if (this.transform == null)
        {
            return new Vector3f();
        }

        Vector3f vector3f = new Vector3f(
            (float) (axis == Axis.X ? factor : 0D),
            (float) (axis == Axis.Y ? factor : 0D),
            (float) (axis == Axis.Z ? factor : 0D)
        );

        Matrix3f matrix = new Matrix3f()
            .rotateX(this.model ? MathUtils.PI : 0F)
            .mul(this.transform.createRotationMatrix());

        matrix.transform(vector3f);

        return vector3f;
    }

    @Override
    public float additiveFactor(TransformOp op)
    {
        UITrackpad reference = op == TransformOp.TRANSLATE ? this.tx : (op == TransformOp.SCALE ? this.sx : this.rx);
        float factor = (float) reference.getValueModifier();

        if (op == TransformOp.TRANSLATE)
        {
            factor *= GizmoTranslateSpeed.multiplier();
        }

        return factor;
    }

    /** @param stand the element whose window the gizmo edits this from while the panel with these fields is closed */
    public void setStand(UIElement stand)
    {
        this.stand = stand;
    }

    @Override
    public UIContext getContext()
    {
        UIContext context = super.getContext();

        return context == null && this.stand != null ? this.stand.getContext() : context;
    }

    public UIPropTransform enableHotkeys()
    {
        return this.enableHotkeys(() -> true);
    }

    public UIPropTransform enableHotkeys(Supplier<Boolean> enabled)
    {
        return this.enableHotkeys(enabled, (op) -> true);
    }

    public UIPropTransform enableHotkeys(Supplier<Boolean> enabled, Predicate<TransformOp> ops)
    {
        IKey category = UIKeys.TRANSFORMS_KEYS_CATEGORY;
        Supplier<Boolean> active = () -> enabled.get() && this.gesture.isEditing();
        Supplier<Boolean> translate = () -> enabled.get() && ops.test(TransformOp.TRANSLATE);
        Supplier<Boolean> scale = () -> enabled.get() && ops.test(TransformOp.SCALE);
        Supplier<Boolean> rotate = () -> enabled.get() && ops.test(TransformOp.ROTATE);

        this.keys().register(Keys.TRANSFORMATIONS_TRANSLATE, () -> this.gesture.enableMode(TransformOp.TRANSLATE)).active(translate).category(category);
        this.keys().register(Keys.TRANSFORMATIONS_SCALE, () -> this.gesture.enableMode(TransformOp.SCALE)).active(scale).category(category);
        this.keys().register(Keys.TRANSFORMATIONS_ROTATE, () -> this.gesture.enableMode(TransformOp.ROTATE)).active(rotate).category(category);
        this.keys().register(Keys.TRANSFORMATIONS_COMBINED, () -> Gizmo.INSTANCE.setMode(GizmoDrawMode.COMBINED)).active(enabled).category(category);
        this.keys().register(Keys.TRANSFORMATIONS_RESET, () ->
        {
            if (this.gesture.isEditing())
            {
                this.gesture.accept();
            }

            this.endGesture();
            this.reset();
            this.refillTransform();
            this.endGesture();
        }).active(() -> enabled.get() && this.transform != null).strict().category(category);
        this.keys().register(Keys.TRANSFORMATIONS_X, () -> this.gesture.setAxis(Axis.X)).active(active).category(category);
        this.keys().register(Keys.TRANSFORMATIONS_Y, () -> this.gesture.setAxis(Axis.Y)).active(active).category(category);
        this.keys().register(Keys.TRANSFORMATIONS_Z, () -> this.gesture.setAxis(Axis.Z)).active(active).category(category);
        this.keys().register(Keys.TRANSFORMATIONS_SPACE_MENU, () -> (this.spaceSource != null ? this.spaceSource.spacePicker : this.spacePicker).open(this.getContext())).active(enabled).category(category);
        this.keys().register(Keys.TRANSFORMATIONS_ROTATION_MODE, this::toggleRotationMode).active(enabled).category(category);

        return this;
    }

    @Override
    public Transform getTransform()
    {
        return this.transform;
    }

    public boolean isEditing()
    {
        return this.gesture.isEditing();
    }

    @Override
    public boolean isUserEditing()
    {
        return this.gesture.isEditing() || this.bend.isDragging() || super.isUserEditing();
    }

    public void refillTransform()
    {
        this.setTransform(this.getTransform());
    }

    @Override
    public void refreshFields()
    {
        this.setTransform(this.transform);
    }

    @Override
    public void gestureStopped()
    {
        this.hasFilled = false;
    }

    private boolean isScaleFieldDragging()
    {
        return this.sx.isDragging() || this.sy.isDragging() || this.sz.isDragging();
    }

    private void syncUniformScaleRow()
    {
        if (this.transform == null || !this.uniformScaleSync || !BBSSettings.uniformScale.get())
        {
            return;
        }

        Vector3f scale = this.transform.scale;

        if ((scale.x == scale.y && scale.y == scale.z) != this.isScaleRowCollapsed())
        {
            this.toggleUniformScale();
        }
    }

    public void setTransform(Transform transform)
    {
        this.transform = transform;
        this.syncSecondaryVisibility();
        this.secondaryRotation.fill(transform);
        this.bend.fill(transform);
        this.syncRotationMode();

        if (transform == null)
        {
            this.hasFilled = false;
            this.gesture.stopEditing();
            this.fillT(0, 0, 0);
            this.fillS(1, 1, 1);
            this.fillR(0, 0, 0);
            this.fillP(0, 0, 0);

            return;
        }

        if (this.hasFilled && this.filledSource == transform && this.filled.equals(transform))
        {
            return;
        }

        this.hasFilled = true;
        this.filledSource = transform;
        this.filled.copy(transform);

        if (!this.gesture.isEditing() && !this.isScaleFieldDragging())
        {
            this.syncUniformScaleRow();
        }

        this.fillT(transform.translate.x, transform.translate.y, transform.translate.z);
        this.fillS(transform.scale.x, transform.scale.y, transform.scale.z);
        this.fillP(transform.pivot.x, transform.pivot.y, transform.pivot.z);

        if (transform.rotationMode == Transform.RotationMode.QUATERNION)
        {
            this.fillQ(transform.quat.x, transform.quat.y, transform.quat.z, transform.quat.w);

            Vector3f euler = Matrices.toEulerZYXRadians(transform.quat, new Vector3f());
            this.fillR(MathUtils.toDeg(euler.x), MathUtils.toDeg(euler.y), MathUtils.toDeg(euler.z));
        }
        else
        {
            this.fillR(MathUtils.toDeg(transform.rotate.x), MathUtils.toDeg(transform.rotate.y), MathUtils.toDeg(transform.rotate.z));
        }
    }

    private void syncRotationMode()
    {
        boolean quat = this.transform != null && this.transform.rotationMode == Transform.RotationMode.QUATERNION;

        if (quat == this.quatFields)
        {
            return;
        }

        this.quatFields = quat;
        this.rotateRow.removeAll();

        if (quat)
        {
            this.rotateRow.add(this.iconR, this.qw, this.qx, this.qy, this.qz);
        }
        else
        {
            this.rotateRow.add(this.iconR, this.rx, this.ry, this.rz);
        }

        UIElement parentContainer = this.getParentContainer();

        if (parentContainer != null)
        {
            parentContainer.resize();
        }
    }

    private void fillQ(float x, float y, float z, float w)
    {
        this.qx.setValue(x);
        this.qy.setValue(y);
        this.qz.setValue(z);
        this.qw.setValue(w);
    }

    private void setQuatFromFields()
    {
        if (this.transform == null)
        {
            return;
        }

        Quaternionf quat = new Quaternionf((float) this.qx.value, (float) this.qy.value, (float) this.qz.value, (float) this.qw.value);

        if (quat.lengthSquared() < 1.0E-8F)
        {
            return;
        }

        this.setRQuat(quat.normalize());
    }

    public void toggleRotationMode()
    {
        if (this.transform == null)
        {
            return;
        }

        boolean quaternion = this.transform.rotationMode != Transform.RotationMode.QUATERNION;

        this.preCallback();
        this.applyRotationMode(quaternion);
        this.postCallback();
        this.setTransform(this.transform);
        this.endGesture();
        UIUtils.playClick();
    }

    protected void applyRotationMode(boolean quaternion)
    {
        if (quaternion)
        {
            this.transform.setModeQuaternion();
        }
        else
        {
            this.transform.setModeEuler();
        }
    }

    @Override
    public void setT(Axis axis, double x, double y, double z)
    {
        if (this.transform == null)
        {
            return;
        }

        this.preCallback();
        this.transform.translate.set((float) x, (float) y, (float) z);
        this.postCallback();
    }

    @Override
    public void setS(Axis axis, double x, double y, double z)
    {
        if (this.transform == null)
        {
            return;
        }

        this.preCallback();
        this.transform.scale.set((float) x, (float) y, (float) z);
        this.postCallback();
    }

    @Override
    public void setR(Axis axis, double x, double y, double z)
    {
        if (this.transform == null)
        {
            return;
        }

        this.preCallback();

        if (this.transform.rotationMode == Transform.RotationMode.QUATERNION)
        {
            this.transform.quat.set(Matrices.toQuaternionZYXDegrees((float) x, (float) y, (float) z));
        }
        else
        {
            this.transform.rotate.set(MathUtils.toRad((float) x), MathUtils.toRad((float) y), MathUtils.toRad((float) z));
        }

        this.postCallback();
    }

    @Override
    public void setRQuat(Quaternionf quat)
    {
        if (this.transform == null)
        {
            return;
        }

        this.preCallback();
        this.transform.quat.set(quat);
        this.transform.rotationMode = Transform.RotationMode.QUATERNION;
        this.postCallback();
    }

    @Override
    public void setP(Axis axis, double x, double y, double z)
    {
        if (this.transform == null)
        {
            return;
        }

        this.preCallback();
        this.transform.pivot.set((float) x, (float) y, (float) z);
        this.postCallback();
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        if (this.gesture.keyPressed(context))
        {
            return true;
        }

        return super.subKeyPressed(context);
    }

    @Override
    public void render(UIContext context)
    {
        this.syncSecondaryVisibility();
        this.gesture.pump(context);

        super.render(context);

        TransformGestureHud.render(context, this.gesture, this.area);
    }

    private void syncSecondaryVisibility()
    {
        boolean visible = this.rotateRow.isVisible() && !this.isRotationChannelOnly()
            && BBSSettings.editorRotation2 != null && BBSSettings.editorRotation2.get();
        if (this.secondaryRotation.isVisible() != visible)
        {
            this.setRowVisible(this.secondaryRotation, visible);
            if (visible) this.addAfter(this.rotateRow, this.secondaryRotation);
            else this.secondaryRotation.removeFromParent();
            UIElement container = this.getParentContainer();
            if (container != null) container.resize();
        }
    }

    public void setR2(Axis axis, double x, double y, double z)
    {
        if (this.transform == null) return;
        Vector3f target = new Vector3f(MathUtils.toRad((float) x), MathUtils.toRad((float) y), MathUtils.toRad((float) z));
        if (axis == null) this.editSecondaryRotation(value -> value.rotate2.set(target));
        else
        {
            Vector3f delta = target.sub(this.transform.rotate2);
            this.editSecondaryRotation(value -> value.rotate2.add(delta));
        }
        this.refillTransform();
    }

    protected void editSecondaryRotation(Consumer<Transform> edit)
    {
        this.preCallback();
        edit.accept(this.transform);
        this.postCallback();
    }

    /** Edits the bend of the pose, for every bone the editor edits at once. */
    protected void editBend(Consumer<PoseTransform> edit)
    {
        if (this.transform instanceof PoseTransform pose)
        {
            this.preCallback();
            edit.accept(pose);
            this.postCallback();
        }
    }

    @Override
    protected void appendClipboard(ListType list)
    {
        list.addDouble(this.secondaryRotation.x.value);
        list.addDouble(this.secondaryRotation.y.value);
        list.addDouble(this.secondaryRotation.z.value);

        if (this.bend.hasAngles())
        {
            Vector3f angles = this.bend.get();

            list.addDouble(angles.x);
            list.addDouble(angles.y);
            list.addDouble(angles.z);
        }
    }

    @Override
    public void pasteAll(ListType list)
    {
        super.pasteAll(list);
        Vector3d rotation = list.size() >= 15 ? this.getVector(list, 12) : new Vector3d();
        this.setR2(null, rotation.x, rotation.y, rotation.z);

        if (list.size() >= 18)
        {
            this.bend.set(this.getVector(list, 15).get(new Vector3f()));
        }
    }

    @Override
    protected boolean isPivotLocked()
    {
        return BBSSettings.disablePivotTransform.get();
    }

    @Override
    protected void reset()
    {
        super.reset();
        this.setR2(null, 0D, 0D, 0D);
        this.bend.set(new Vector3f());
    }

    @Override
    public void invert()
    {
        super.invert();
        this.setR2(null, -this.secondaryRotation.x.value, -this.secondaryRotation.y.value, -this.secondaryRotation.z.value);
        this.bend.invert();
    }
}
