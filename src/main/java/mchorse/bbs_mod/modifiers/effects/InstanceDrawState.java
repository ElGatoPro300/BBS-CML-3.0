package mchorse.bbs_mod.modifiers.effects;

import mchorse.bbs_mod.modifiers.trail.TrailInstance;
import mchorse.bbs_mod.modifiers.trail.TrailLimbDeltas;
import mchorse.bbs_mod.modifiers.trail.TrailRotation;

import java.util.ArrayList;
import java.util.List;

/**
 * How one copy of a generator is going to be drawn, in a form that modifiers
 * can add to without knowing each other. Contributions combine by fixed rules:
 *
 * <ul>
 *   <li>opacity and tint multiply;</li>
 *   <li>translations add;</li>
 *   <li>rotations add (degrees, applied X, Y, Z) and scales multiply, both around the pivot;</li>
 *   <li>the pivot is the last one set;</li>
 *   <li>bone deltas compose per bone (translation and rotation add, scale multiplies);</li>
 *   <li>the shadow is on if anyone asks for it, and the body parts are left out if anyone asks.</li>
 * </ul>
 *
 * Mutable and reused by the caller per copy ({@link #reset}); not thread-safe.
 * Zero-UI, no Minecraft types.
 */
public final class InstanceDrawState
{
    private double alpha = 1D;
    private double tintR = 1D;
    private double tintG = 1D;
    private double tintB = 1D;
    private double translateX;
    private double translateY;
    private double translateZ;
    private double localX;
    private double localY;
    private double localZ;
    private double rotateX;
    private double rotateY;
    private double rotateZ;
    private double scaleX = 1D;
    private double scaleY = 1D;
    private double scaleZ = 1D;
    private double pivotX;
    private double pivotY;
    private double pivotZ;
    private TrailLimbDeltas limbs = TrailLimbDeltas.NONE;
    private boolean shadow;
    private boolean skipBodyParts;
    private final List<ICopyDrawEffect> effects = new ArrayList<>();

    /** The state of a copy as the Trail planned it. */
    public static InstanceDrawState of(TrailInstance instance)
    {
        InstanceDrawState state = new InstanceDrawState();

        state.load(instance);

        return state;
    }

    /** Puts the state back to a plan, reusing this object. */
    public void load(TrailInstance instance)
    {
        TrailRotation rotation = instance.rotation();

        this.reset();
        this.alpha = instance.alpha();
        this.translateX = instance.offsetX();
        this.translateY = instance.offsetY();
        this.translateZ = instance.offsetZ();
        this.localX = instance.localOffset().x();
        this.localY = instance.localOffset().y();
        this.localZ = instance.localOffset().z();
        this.scaleX = instance.scaleX();
        this.scaleY = instance.scaleY();
        this.scaleZ = instance.scaleZ();
        this.rotateX = rotation.x();
        this.rotateY = rotation.y();
        this.rotateZ = rotation.z();
        this.pivotX = rotation.pivotX();
        this.pivotY = rotation.pivotY();
        this.pivotZ = rotation.pivotZ();
        this.limbs = instance.limbs();
        this.shadow = instance.shadow();
    }

    /** Back to a plain, fully opaque, untransformed copy. */
    public void reset()
    {
        this.alpha = 1D;
        this.tintR = this.tintG = this.tintB = 1D;
        this.translateX = this.translateY = this.translateZ = 0D;
        this.localX = this.localY = this.localZ = 0D;
        this.rotateX = this.rotateY = this.rotateZ = 0D;
        this.scaleX = this.scaleY = this.scaleZ = 1D;
        this.pivotX = this.pivotY = this.pivotZ = 0D;
        this.limbs = TrailLimbDeltas.NONE;
        this.shadow = false;
        this.skipBodyParts = false;
        this.effects.clear();
    }

    /* Contributions: every one of these combines with what is already there. */

    public void multiplyAlpha(double factor)
    {
        this.alpha *= Math.max(0D, factor);
    }

    public void multiplyTint(double r, double g, double b)
    {
        this.tintR *= r;
        this.tintG *= g;
        this.tintB *= b;
    }

    public void translate(double x, double y, double z)
    {
        this.translateX += x;
        this.translateY += y;
        this.translateZ += z;
    }

    public void rotate(double x, double y, double z)
    {
        this.rotateX += x;
        this.rotateY += y;
        this.rotateZ += z;
    }

    public void scale(double x, double y, double z)
    {
        this.scaleX *= x;
        this.scaleY *= y;
        this.scaleZ *= z;
    }

    /** The point the rotation and the scale keep fixed; the last contribution wins. */
    public void pivot(double x, double y, double z)
    {
        this.pivotX = x;
        this.pivotY = y;
        this.pivotZ = z;
    }

    public void addLimbs(TrailLimbDeltas deltas)
    {
        this.limbs = TrailLimbDeltas.compose(this.limbs, deltas);
    }

    public void requestShadow()
    {
        this.shadow = true;
    }

    public void hideBodyParts()
    {
        this.skipBodyParts = true;
    }

    public void addEffect(ICopyDrawEffect effect)
    {
        if (effect != null)
        {
            this.effects.add(effect);
        }
    }

    /* What the renderer reads. */

    public double alpha()
    {
        return this.alpha;
    }

    public double tintR()
    {
        return this.tintR;
    }

    public double tintG()
    {
        return this.tintG;
    }

    public double tintB()
    {
        return this.tintB;
    }

    public double translateX()
    {
        return this.translateX;
    }

    public double translateY()
    {
        return this.translateY;
    }

    public double translateZ()
    {
        return this.translateZ;
    }

    /** Translation in the local frame of the form: the matrix stack applies it before the rotation and the scale. */
    public double localX()
    {
        return this.localX;
    }

    public double localY()
    {
        return this.localY;
    }

    public double localZ()
    {
        return this.localZ;
    }

    public double rotateX()
    {
        return this.rotateX;
    }

    public double rotateY()
    {
        return this.rotateY;
    }

    public double rotateZ()
    {
        return this.rotateZ;
    }

    public double scaleX()
    {
        return this.scaleX;
    }

    public double scaleY()
    {
        return this.scaleY;
    }

    public double scaleZ()
    {
        return this.scaleZ;
    }

    public double pivotX()
    {
        return this.pivotX;
    }

    public double pivotY()
    {
        return this.pivotY;
    }

    public double pivotZ()
    {
        return this.pivotZ;
    }

    public TrailLimbDeltas limbs()
    {
        return this.limbs;
    }

    public boolean shadow()
    {
        return this.shadow;
    }

    public boolean skipBodyParts()
    {
        return this.skipBodyParts;
    }

    public List<ICopyDrawEffect> effects()
    {
        return this.effects;
    }

    /** Whether the copy needs a local offset, a rotation or a scale on top of its position. */
    public boolean hasLocalTransform()
    {
        return this.scaleX != 1D || this.scaleY != 1D || this.scaleZ != 1D
            || this.rotateX != 0D || this.rotateY != 0D || this.rotateZ != 0D
            || this.localX != 0D || this.localY != 0D || this.localZ != 0D;
    }

    public boolean isTinted()
    {
        return this.tintR != 1D || this.tintG != 1D || this.tintB != 1D;
    }
}
