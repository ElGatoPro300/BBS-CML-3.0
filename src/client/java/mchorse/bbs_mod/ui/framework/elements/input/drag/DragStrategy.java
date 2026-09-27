package mchorse.bbs_mod.ui.framework.elements.input.drag;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.ui.utils.GizmoJacobian;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;

/**
 * Base class for an active transform gesture strategy.
 */
public abstract class DragStrategy
{
    public static final float FINE_DRAG_FACTOR = 0.1F;

    protected static final float STEP_MODIFIER = 5F;
    protected static final float TRACKBALL_WHEEL_DEG = 5F;

    private static final boolean LOG_DRAG = false;
    private static final String DRAG_LOG_FILE = "drag-log.txt";

    private static final float LOG_STEP_DEG = 5F;
    private static final float LOG_STEP_TRANSLATE = 0.25F;
    private static final float LOG_STEP_SCALE = 0.05F;

    protected final DragContext ctx;
    protected final TransformOp op;
    protected final Axis axis;
    protected final Axis axis2;

    protected boolean hasStart;

    private boolean logInitialized;
    private int logCounter;
    private final Quaternionf logLastRotation = new Quaternionf();
    private final Vector3f logLastTranslate = new Vector3f();
    private final Vector3f logLastScale = new Vector3f();

    protected DragStrategy(DragContext ctx, TransformOp op, Axis axis, Axis axis2)
    {
        this.ctx = ctx;
        this.op = op;
        this.axis = axis;
        this.axis2 = axis2;
    }

    public final TransformOp op()
    {
        return this.op;
    }

    public abstract void begin(int mouseX, int mouseY);

    public abstract void update(int mouseX, int mouseY);

    public abstract void applyNumeric(double value);

    public boolean usesFineCursor()
    {
        return true;
    }

    public boolean scroll(UIContext context)
    {
        return false;
    }

    public String readout()
    {
        return null;
    }

    public boolean isSphere()
    {
        return false;
    }

    public boolean isView()
    {
        return false;
    }

    public boolean isScreenTranslate()
    {
        return false;
    }

    public boolean isScaleAll()
    {
        return false;
    }

    public String editingTargetLabel()
    {
        return null;
    }

    public boolean acceptsNumeric()
    {
        return true;
    }

    public boolean handleNumericAxisKey(int key)
    {
        return false;
    }

    public String numericPrefix()
    {
        return "";
    }

    public float accumulatedRotateDeg()
    {
        return 0F;
    }

    public Vector3f initialRingVec()
    {
        return null;
    }

    public Vector3f ringAxisDir()
    {
        return null;
    }

    protected static float applyStepModifiers(float step)
    {
        if (Window.isAltPressed())
        {
            step /= STEP_MODIFIER;
        }

        if (Window.isCtrlPressed())
        {
            step *= STEP_MODIFIER;
        }

        return step;
    }

    protected static double snap(double value, float step)
    {
        return step <= 0F ? value : Math.round(value / step) * (double) step;
    }

    protected static void appendAxis(StringBuilder builder, String label, float value)
    {
        if (builder.length() > 0)
        {
            builder.append("  ");
        }

        builder.append(label).append(' ').append(String.format("%+.3f", value));
    }

    protected String axisDeltaReadout(Vector3f delta, boolean allAxes)
    {
        StringBuilder builder = new StringBuilder();

        if (allAxes || this.axis == Axis.X || this.axis2 == Axis.X)
        {
            appendAxis(builder, "X", delta.x);
        }

        if (allAxes || this.axis == Axis.Y || this.axis2 == Axis.Y)
        {
            appendAxis(builder, "Y", delta.y);
        }

        if (allAxes || this.axis == Axis.Z || this.axis2 == Axis.Z)
        {
            appendAxis(builder, "Z", delta.z);
        }

        return builder.length() == 0 ? null : builder.toString();
    }

    protected String freeRotateReadout()
    {
        Transform transform = this.ctx.transform();

        Vector3f start = RotationDragMath.sourceEuler(this.ctx.cache());
        Vector3f now = transform.rotationMode == Transform.RotationMode.QUATERNION
            ? Matrices.toCompatibleEulerZYXRadians(transform.quat, start, new Vector3f())
            : transform.rotate;

        return String.format("X %+.1f°  Y %+.1f°  Z %+.1f°",
            MathUtils.toDeg(now.x - start.x),
            MathUtils.toDeg(now.y - start.y),
            MathUtils.toDeg(now.z - start.z));
    }

    protected boolean refuseConstrainedRotation()
    {
        return this.op == TransformOp.ROTATE && this.ctx.rotationConstrained();
    }

    protected Vector3f numericTranslateOffset(double value)
    {
        Vector3f offset = this.spaceTranslateOffset(value, this.axis, this.axis2);

        if (offset != null)
        {
            return offset;
        }

        if (this.ctx.space().isLocal())
        {
            offset = this.ctx.localTranslateVector(value, this.axis);

            if (this.axis2 != null)
            {
                offset.add(this.ctx.localTranslateVector(value, this.axis2));
            }

            return offset;
        }

        offset = new Vector3f();

        if (this.axis == Axis.X || this.axis2 == Axis.X) offset.x = (float) value;
        if (this.axis == Axis.Y || this.axis2 == Axis.Y) offset.y = (float) value;
        if (this.axis == Axis.Z || this.axis2 == Axis.Z) offset.z = (float) value;

        return offset;
    }

    protected Vector3f spaceTranslateOffset(double value, Axis axis, Axis axis2)
    {
        GizmoDrag drag = this.ctx.drag();

        if (drag == null || axis == null)
        {
            return null;
        }

        Matrix3f translateBasis = GizmoJacobian.inverse(drag.translateJacobian).mul(drag.frameBasis(this.ctx.space()));
        Vector3f offset = translateBasis.getColumn(axis.ordinal(), new Vector3f()).mul((float) value);

        if (axis2 != null)
        {
            offset.add(translateBasis.getColumn(axis2.ordinal(), new Vector3f()).mul((float) value));
        }

        return offset;
    }

    protected void numericTranslate(double value)
    {
        Transform cache = this.ctx.cache();
        Vector3f offset = this.numericTranslateOffset(value);

        this.ctx.writeTranslate(
            cache.translate.x + offset.x,
            cache.translate.y + offset.y,
            cache.translate.z + offset.z
        );
    }

    protected void numericScale(double value, boolean all)
    {
        Transform cache = this.ctx.cache();
        Vector3f s = new Vector3f(cache.scale);

        if (all || this.axis == Axis.X || this.axis2 == Axis.X) s.x = (float) (cache.scale.x * value);
        if (all || this.axis == Axis.Y || this.axis2 == Axis.Y) s.y = (float) (cache.scale.y * value);
        if (all || this.axis == Axis.Z || this.axis2 == Axis.Z) s.z = (float) (cache.scale.z * value);

        this.ctx.writeScale(s.x, s.y, s.z);
    }

    protected void numericRotate(double value)
    {
        boolean quatMode = this.ctx.transform().rotationMode == Transform.RotationMode.QUATERNION;

        Vector3f source = quatMode
            ? Matrices.toEulerZYXRadians(this.ctx.cache().quat, new Vector3f())
            : this.ctx.cache().rotate;

        float rx = MathUtils.toDeg(source.x);
        float ry = MathUtils.toDeg(source.y);
        float rz = MathUtils.toDeg(source.z);

        if (this.axis == Axis.X || this.axis2 == Axis.X) rx += value;
        if (this.axis == Axis.Y || this.axis2 == Axis.Y) ry += value;
        if (this.axis == Axis.Z || this.axis2 == Axis.Z) rz += value;

        if (quatMode)
        {
            this.ctx.writeRotationQuat(Matrices.toQuaternionZYXDegrees(rx, ry, rz));
        }
        else
        {
            this.ctx.writeRotateDeg(rx, ry, rz);
        }
    }

    protected void numericAxisRotation(double degrees, Vector3f localAxis)
    {
        if (localAxis.lengthSquared() < 1.0E-8F)
        {
            return;
        }

        Vector3f source = this.ctx.cache().rotate;

        RotationDragMath.applyLocalDelta(
            this.ctx,
            new Matrix3f().rotation(MathUtils.toRad((float) degrees), localAxis),
            source
        );
    }

    public final void logDrag()
    {
        if (!LOG_DRAG)
        {
            return;
        }

        Transform now = this.ctx.transform();
        Quaternionf rotation = now.createRotation();

        boolean firstOfGesture = !this.logInitialized;
        float rotStep = firstOfGesture ? Float.MAX_VALUE : quatAngleDeg(this.logLastRotation, rotation);
        float transStep = firstOfGesture ? Float.MAX_VALUE : now.translate.distance(this.logLastTranslate);
        float scaleStep = firstOfGesture ? Float.MAX_VALUE : now.scale.distance(this.logLastScale);

        String reason;

        if (firstOfGesture) reason = "grab";
        else if (rotStep >= LOG_STEP_DEG) reason = String.format("Δrot %.1f°", rotStep);
        else if (transStep >= LOG_STEP_TRANSLATE) reason = String.format("Δpos %.3f", transStep);
        else if (scaleStep >= LOG_STEP_SCALE) reason = String.format("Δscale %.3f", scaleStep);
        else return;

        this.logLastRotation.set(rotation);
        this.logLastTranslate.set(now.translate);
        this.logLastScale.set(now.scale);
        this.logInitialized = true;
        this.logCounter++;

        File file = BBSMod.getGamePath(DRAG_LOG_FILE);

        writeDragLog(file, this.buildDragLog(reason, rotation), firstOfGesture);

        if (firstOfGesture)
        {
            System.out.println("[gizmo drag] logging gesture to " + file.getAbsolutePath());
        }
    }

    private static void writeDragLog(File file, String text, boolean truncate)
    {
        try (FileWriter writer = new FileWriter(file, !truncate))
        {
            writer.write(text);
        }
        catch (IOException e)
        {
            System.out.println("[gizmo drag] failed to write " + file.getAbsolutePath() + ": " + e.getMessage());
        }
    }

    private String buildDragLog(String reason, Quaternionf nowQuat)
    {
        Transform cache = this.ctx.cache();
        Transform now = this.ctx.transform();
        TransformSpace space = this.ctx.space();

        Vector3f cacheEuler = cache.getEulerRotation(new Vector3f());
        Vector3f nowEuler = now.getEulerRotation(new Vector3f());
        float turnedDeg = quatAngleDeg(cache.createRotation(), nowQuat);

        StringBuilder b = new StringBuilder();

        b.append("\n──────── gizmo drag #").append(this.logCounter).append("  (").append(reason).append(") ────────\n");
        b.append("  op=").append(this.op)
            .append("  style=").append(this.getClass().getSimpleName())
            .append("  axis=").append(this.axis).append(this.axis2 != null ? ("+" + this.axis2) : "")
            .append("  space=").append(space)
            .append("  mode=").append(now.rotationMode)
            .append("  target=").append(this.ctx.targetName()).append('\n');
        b.append("  flags: model=").append(this.ctx.isModel())
            .append(" sphere=").append(this.isSphere())
            .append(" view=").append(this.isView())
            .append(" screenT=").append(this.isScreenTranslate())
            .append(" sphereR=").append(fmt(this.ctx.sphereWorldRadius())).append('\n');

        b.append("  translate: ").append(fmtVec(cache.translate)).append(" -> ").append(fmtVec(now.translate))
            .append("   Δ ").append(fmtVec(new Vector3f(now.translate).sub(cache.translate))).append('\n');
        b.append("  scale:     ").append(fmtVec(cache.scale)).append(" -> ").append(fmtVec(now.scale))
            .append("   Δ ").append(fmtVec(new Vector3f(now.scale).sub(cache.scale))).append('\n');
        b.append("  euler°:    ").append(fmtVecDeg(cacheEuler)).append(" -> ").append(fmtVecDeg(nowEuler))
            .append("   Δ ").append(fmtVecDeg(new Vector3f(nowEuler).sub(cacheEuler))).append('\n');
        b.append("  quat:      ").append(fmtQuat(nowQuat))
            .append("   turned ").append(fmt(turnedDeg)).append("° from grab\n");

        GizmoDrag drag = this.ctx.drag();

        if (drag != null)
        {
            b.append("  rotateAxes     ").append(fmtBasis(drag.rotateAxes))
                .append(drag.hasRotateAxes ? "  [measured]" : "  [UNSET - identity default]").append('\n');
            b.append("  frameAxes set  ").append(drag.hasFrameAxes()).append('\n');
            b.append("  gizmoWorldAxes ").append(fmtBasis(drag.gizmoWorldAxes)).append('\n');
            b.append("  frameBasis     ").append(fmtBasis(drag.frameBasis(space))).append('\n');
        }
        else
        {
            b.append("  gizmo frame: <no ray drag>\n");
        }

        float pieDeg = this.accumulatedRotateDeg();
        String readout = this.readout();

        if (pieDeg != 0F)
        {
            b.append("  pie=").append(fmt(pieDeg)).append("°\n");
        }

        if (readout != null)
        {
            b.append("  readout: ").append(readout).append('\n');
        }

        return b.toString();
    }

    private static float quatAngleDeg(Quaternionf a, Quaternionf b)
    {
        Quaternionf delta = new Quaternionf(a).conjugate().mul(b).normalize();

        return (float) Math.toDegrees(2.0 * Math.acos(Math.min(1F, Math.abs(delta.w))));
    }

    private static String fmt(float value)
    {
        return String.format("%.3f", value);
    }

    private static String fmtVec(Vector3f v)
    {
        return String.format("(%+.3f, %+.3f, %+.3f)", v.x, v.y, v.z);
    }

    private static String fmtVecDeg(Vector3f radians)
    {
        return String.format("(%+.2f, %+.2f, %+.2f)", MathUtils.toDeg(radians.x), MathUtils.toDeg(radians.y), MathUtils.toDeg(radians.z));
    }

    private static String fmtQuat(Quaternionf q)
    {
        return String.format("(w%+.4f x%+.4f y%+.4f z%+.4f)", q.w, q.x, q.y, q.z);
    }

    private static String fmtBasis(Matrix3f m)
    {
        return String.format("X%s Y%s Z%s",
            fmtVec(m.getColumn(0, new Vector3f())),
            fmtVec(m.getColumn(1, new Vector3f())),
            fmtVec(m.getColumn(2, new Vector3f())));
    }
}
