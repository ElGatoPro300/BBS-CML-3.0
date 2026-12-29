package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.instances.InstanceContext;

import org.joml.Vector3d;

import java.util.List;

/**
 * One instance of a Trail at a tick: the original (index 0) or a copy. For
 * nested Trails it is the composition of one instance per Trail.
 *
 * @param time    the time the instance shows (the tick for the original)
 * @param frozen  a snapshot taken in freeze mode (otherwise it follows the form with a delay)
 * @param visible the form existed at {@code time}; hidden copies are not drawn
 * @param alpha   final opacity (curve, rules and fade-in applied)
 * @param anchor  index of the {@link TrailAnchor} (frozen copies)
 * @param context the instance context the modifiers after the Trail see
 * @param limbs    per-bone transform changes of the copy ({@link CopyLimbDeltas#NONE} for none)
 * @param rotation rotation and pivot of the copy ({@link CopyRotation#NONE} for none)
 * @param ages    ticks each Trail of the nesting (outermost first) moved this instance back; empty for a single Trail
 * @param livePose a frozen copy whose pose, procedural animation and properties run instead of staying at the instant it was left
 *                ({@link TrailFreezeMode#POSITION}, or the anchor {@link TrailAnchor#FOLLOW_ALL}): see {@link #poseTime(double)}
 * @param poseLag ticks the live pose runs behind the present: 0 for a copy that keeps only its position, the lag of a copy that follows the
 *                form for Follow all; not used when the pose is not live
 * @param localOffset translation in the local frame of the form ({@link CopyLocalOffset#NONE} for none), see {@link CopyLocalOffset}
 * @param along    a copy that is not frozen goes with the form by its anchor too, and only its pose is behind
 */
public record CopyInstance(
    int index,
    boolean frozen,
    double time,
    boolean visible,
    double alpha,
    boolean shadow,
    int anchor,
    double offsetX,
    double offsetY,
    double offsetZ,
    double scaleX,
    double scaleY,
    double scaleZ,
    InstanceContext context,
    List<Double> ages,
    CopyRotation rotation,
    CopyLimbDeltas limbs,
    boolean livePose,
    double poseLag,
    CopyLocalOffset localOffset,
    CopyFade fade,
    boolean along
)
{
    /** The shape that existed before a sliding copy could go with the form: only a frozen one looks at its anchor. */
    public CopyInstance(
        int index,
        boolean frozen,
        double time,
        boolean visible,
        double alpha,
        boolean shadow,
        int anchor,
        double offsetX,
        double offsetY,
        double offsetZ,
        double scaleX,
        double scaleY,
        double scaleZ,
        InstanceContext context,
        List<Double> ages,
        CopyRotation rotation,
        CopyLimbDeltas limbs,
        boolean livePose,
        double poseLag,
        CopyLocalOffset localOffset,
        CopyFade fade
    )
    {
        this(index, frozen, time, visible, alpha, shadow, anchor, offsetX, offsetY, offsetZ, scaleX, scaleY, scaleZ, context, ages, rotation, limbs, livePose, poseLag, localOffset, fade, false);
    }

    /** The shape that existed before the fade left to the nesting: the opacity is final. */
    public CopyInstance(
        int index,
        boolean frozen,
        double time,
        boolean visible,
        double alpha,
        boolean shadow,
        int anchor,
        double offsetX,
        double offsetY,
        double offsetZ,
        double scaleX,
        double scaleY,
        double scaleZ,
        InstanceContext context,
        List<Double> ages,
        CopyRotation rotation,
        CopyLimbDeltas limbs,
        boolean livePose,
        double poseLag,
        CopyLocalOffset localOffset
    )
    {
        this(index, frozen, time, visible, alpha, shadow, anchor, offsetX, offsetY, offsetZ, scaleX, scaleY, scaleZ, context, ages, rotation, limbs, livePose, poseLag, localOffset, null);
    }

    /** The same instance with another opacity. */
    public CopyInstance withAlpha(double alpha)
    {
        return new CopyInstance(
            this.index, this.frozen, this.time, this.visible, alpha, this.shadow, this.anchor, this.offsetX, this.offsetY, this.offsetZ,
            this.scaleX, this.scaleY, this.scaleZ, this.context, this.ages, this.rotation, this.limbs, this.livePose, this.poseLag, this.localOffset, null, this.along
        );
    }

    /** The same instance, that many times its size on each axis. */
    public CopyInstance withScale(Vector3d times)
    {
        return new CopyInstance(
            this.index, this.frozen, this.time, this.visible, this.alpha, this.shadow, this.anchor, this.offsetX, this.offsetY, this.offsetZ,
            this.scaleX * times.x, this.scaleY * times.y, this.scaleZ * times.z, this.context, this.ages, this.rotation, this.limbs, this.livePose, this.poseLag, this.localOffset, this.fade, this.along
        );
    }

    /** The same instance with other changes of its bones. */
    public CopyInstance withLimbs(CopyLimbDeltas limbs)
    {
        return new CopyInstance(
            this.index, this.frozen, this.time, this.visible, this.alpha, this.shadow, this.anchor, this.offsetX, this.offsetY, this.offsetZ,
            this.scaleX, this.scaleY, this.scaleZ, this.context, this.ages, this.rotation, limbs, this.livePose, this.poseLag, this.localOffset, this.fade, this.along
        );
    }

    /** The same instance in another place of the form. */
    public CopyInstance withLocalOffset(CopyLocalOffset localOffset)
    {
        return new CopyInstance(
            this.index, this.frozen, this.time, this.visible, this.alpha, this.shadow, this.anchor, this.offsetX, this.offsetY, this.offsetZ,
            this.scaleX, this.scaleY, this.scaleZ, this.context, this.ages, this.rotation, this.limbs, this.livePose, this.poseLag, localOffset, this.fade, this.along
        );
    }

    /** The same instance, going with the form by its anchor ({@link #along}). */
    public CopyInstance goingAlong()
    {
        return new CopyInstance(
            this.index, this.frozen, this.time, this.visible, this.alpha, this.shadow, this.anchor, this.offsetX, this.offsetY, this.offsetZ,
            this.scaleX, this.scaleY, this.scaleZ, this.context, this.ages, this.rotation, this.limbs, this.livePose, this.poseLag, this.localOffset, this.fade, true
        );
    }

    public CopyInstance(
        int index,
        boolean frozen,
        double time,
        boolean visible,
        double alpha,
        boolean shadow,
        int anchor,
        double offsetX,
        double offsetY,
        double offsetZ,
        double scaleX,
        double scaleY,
        double scaleZ,
        InstanceContext context
    )
    {
        this(index, frozen, time, visible, alpha, shadow, anchor, offsetX, offsetY, offsetZ, scaleX, scaleY, scaleZ, context, List.of(), CopyRotation.NONE, CopyLimbDeltas.NONE);
    }

    public CopyInstance(
        int index,
        boolean frozen,
        double time,
        boolean visible,
        double alpha,
        boolean shadow,
        int anchor,
        double offsetX,
        double offsetY,
        double offsetZ,
        double scaleX,
        double scaleY,
        double scaleZ,
        InstanceContext context,
        List<Double> ages
    )
    {
        this(index, frozen, time, visible, alpha, shadow, anchor, offsetX, offsetY, offsetZ, scaleX, scaleY, scaleZ, context, ages, CopyRotation.NONE, CopyLimbDeltas.NONE);
    }

    public CopyInstance(
        int index,
        boolean frozen,
        double time,
        boolean visible,
        double alpha,
        boolean shadow,
        int anchor,
        double offsetX,
        double offsetY,
        double offsetZ,
        double scaleX,
        double scaleY,
        double scaleZ,
        InstanceContext context,
        List<Double> ages,
        CopyRotation rotation
    )
    {
        this(index, frozen, time, visible, alpha, shadow, anchor, offsetX, offsetY, offsetZ, scaleX, scaleY, scaleZ, context, ages, rotation, CopyLimbDeltas.NONE);
    }

    /** The shape that existed before the freeze mode: the pose is read at the same time as the position. */
    public CopyInstance(
        int index,
        boolean frozen,
        double time,
        boolean visible,
        double alpha,
        boolean shadow,
        int anchor,
        double offsetX,
        double offsetY,
        double offsetZ,
        double scaleX,
        double scaleY,
        double scaleZ,
        InstanceContext context,
        List<Double> ages,
        CopyRotation rotation,
        CopyLimbDeltas limbs
    )
    {
        this(index, frozen, time, visible, alpha, shadow, anchor, offsetX, offsetY, offsetZ, scaleX, scaleY, scaleZ, context, ages, rotation, limbs, false, 0D);
    }

    /** The shape that existed before the local offset: the copy is only moved in the world. */
    public CopyInstance(
        int index,
        boolean frozen,
        double time,
        boolean visible,
        double alpha,
        boolean shadow,
        int anchor,
        double offsetX,
        double offsetY,
        double offsetZ,
        double scaleX,
        double scaleY,
        double scaleZ,
        InstanceContext context,
        List<Double> ages,
        CopyRotation rotation,
        CopyLimbDeltas limbs,
        boolean livePose,
        double poseLag
    )
    {
        this(index, frozen, time, visible, alpha, shadow, anchor, offsetX, offsetY, offsetZ, scaleX, scaleY, scaleZ, context, ages, rotation, limbs, livePose, poseLag, CopyLocalOffset.NONE);
    }

    /**
     * The time the pose, the procedural animation and the properties of this instance are read at. The position, the angles and the
     * anchors are always read at {@link #time()}; a copy that keeps only its position reads the rest at the present.
     *
     * @param present the present time of the host (the tick the plan was made at)
     */
    public double poseTime(double present)
    {
        return this.livePose ? present - this.poseLag : this.time;
    }

    /** Whether the copy needs a rotation, scale or pivot on top of its position. */
    public boolean hasLocalTransform()
    {
        return this.scaleX != 1D || this.scaleY != 1D || this.scaleZ != 1D || this.rotation.isRotated() || this.localOffset.isMoved();
    }

    /** Whether the anchor of the copy says where it is. */
    public boolean isAnchored()
    {
        return this.frozen || this.along;
    }

    /** Whether the copy is where the form is now. */
    public boolean followsPosition()
    {
        return this.isAnchored() && this.getAnchor().followsPosition();
    }

    /** Whether the copy looks where the form does now. */
    public boolean followsRotation()
    {
        return this.isAnchored() && this.getAnchor().followsRotation();
    }

    public TrailAnchor getAnchor()
    {
        return TrailAnchor.fromIndex(this.anchor);
    }
}
