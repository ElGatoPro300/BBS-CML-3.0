package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.models.mineimator.MineimatorAxes;
import mchorse.bbs_mod.models.mineimator.MineimatorRig;

import org.joml.Matrix4d;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** An object of the scene with where it is at the frame the scene is at. */
public final class MineimatorNode
{
    private static final Set<MineimatorValue> MULTIPLIED = EnumSet.of(
        MineimatorValue.SCA_X, MineimatorValue.SCA_Y, MineimatorValue.SCA_Z, MineimatorValue.ALPHA, MineimatorValue.VISIBLE,
        MineimatorValue.RGB_MUL, MineimatorValue.HSB_MUL, MineimatorValue.GLOW_COLOR
    );

    /** What a shake or a wave needs to move something. */
    private static final Set<MineimatorValue> MODIFIERS = EnumSet.copyOf(Arrays.stream(MineimatorValue.values()).filter(MineimatorValue::isMoving).toList());

    public final MineimatorTimeline timeline;
    /** The part of the model it moves, or {@code null}. */
    public final MineimatorRig.Part part;
    /** Where its geometry starts from its place (X, depth, height). */
    public final Vector3d pivot;

    final MineimatorTrack track;
    /** The animation layers that are not hidden. */
    final List<MineimatorNode> layers = new ArrayList<>();
    final List<MineimatorNode> children = new ArrayList<>();
    /** The objects its keyframes point at: something to follow, to look at... */
    final List<MineimatorNode> targets = new ArrayList<>();
    /** Every object of the scene by its id. */
    private final Map<String, MineimatorNode> scene;
    private final boolean modified;
    MineimatorNode parent;
    /** The model a part belongs to. */
    MineimatorNode owner;
    /** The part of another model whose pose it takes, or {@code null}. */
    MineimatorNode twin;
    /** From what holds the part to where the part is at rest. */
    Matrix4d rest = new Matrix4d();

    /** Its place, turn and scale in the world, in units and in the axes of the project. */
    final Matrix4d matrix = new Matrix4d();
    final Matrix4d local = new Matrix4d();
    /** Its matrix before it reaches for its target. */
    final Matrix4d unsolved = new Matrix4d();
    /** The turn that makes it reach for its target, or {@code null} before the first time. */
    Matrix4d joint;
    double jointBend;
    /** The curve of a path, or {@code null}. */
    MineimatorPath path;
    /** Whether it has to be placed again. */
    boolean stale;
    /** What the bend adds to what hangs from it. */
    final Vector3d bend = new Vector3d();
    double alpha = 1D;
    boolean visible = true;
    int multiply = 0xFFFFFF;
    int add;
    int subtract;
    int mix;
    double mixAmount;
    int glow = 0xFFFFFF;
    double emissive;
    /** The hue, saturation and brightness that are added and that multiply. */
    int shiftAdd;
    int shiftSubtract;
    int shiftMultiply = 0xFFFFFF;

    MineimatorNode(MineimatorTimeline timeline, Map<String, MineimatorNode> scene, MineimatorRig.Part part, Vector3d pivot)
    {
        this.timeline = timeline;
        this.part = part;
        this.pivot = pivot;
        this.track = new MineimatorTrack(timeline);
        this.scene = scene;
        this.modified = MODIFIERS.stream().anyMatch(this.track::uses);
    }

    public MineimatorNode getParent()
    {
        return this.parent;
    }

    public List<MineimatorNode> getChildren()
    {
        return this.children;
    }

    public MineimatorNode getOwner()
    {
        return this.owner;
    }

    /** A number with what the animation layers of the object do to it. */
    public double get(MineimatorValue value)
    {
        double number = this.track.get(value);

        for (MineimatorNode layer : this.layers)
        {
            double other = layer.track.get(value);

            if (MULTIPLIED.contains(value))
            {
                number = value.kind == MineimatorValue.Kind.COLOR ? MineimatorMath.multiply((int) number, (int) other) : number * other;
            }
            else if (value.kind == MineimatorValue.Kind.COLOR)
            {
                number = MineimatorMath.add((int) number, (int) other);
            }
            else if (value.kind == MineimatorValue.Kind.REAL)
            {
                number += other - value.fallback;
            }
            else if (layer.track.uses(value))
            {
                number = other;
            }
        }

        return number;
    }

    public boolean is(MineimatorValue value)
    {
        return this.get(value) > 0D;
    }

    int color(MineimatorValue value)
    {
        return (int) this.get(value);
    }

    /** {@code ""} when it is not set. */
    public String text(MineimatorValue value)
    {
        String text = this.track.text(value);

        for (MineimatorNode layer : this.layers)
        {
            if (!layer.track.text(value).isEmpty())
            {
                text = layer.track.text(value);
            }
        }

        return text;
    }

    /** The object a value points at, or {@code null}. */
    MineimatorNode getTarget(MineimatorValue value)
    {
        String id = this.text(value);

        return id.isEmpty() ? null : this.scene.get(id);
    }

    /** The same without its layers. */
    MineimatorNode getOwnTarget(MineimatorValue value)
    {
        String id = this.track.text(value);

        return id.isEmpty() ? null : this.scene.get(id);
    }

    /** Whether something shakes it or waves it at some frame. */
    boolean isModified()
    {
        return this.modified || this.layers.stream().anyMatch(MineimatorNode::isModified);
    }

    /** Whether it reaches for something. */
    boolean isSolved()
    {
        return this.joint != null && this.getTarget(MineimatorValue.IK_TARGET) != null;
    }

    Vector3d getPosition()
    {
        return this.matrix.getTranslation(new Vector3d());
    }

    Vector3d vector(MineimatorValue x)
    {
        return new Vector3d(this.get(x), this.get(x.axis(1)), this.get(x.axis(2)));
    }

    /** The turn of its own keyframes: the layers turn it apart. */
    Vector3d getTurn()
    {
        return new Vector3d(this.track.get(MineimatorValue.ROT_X), this.track.get(MineimatorValue.ROT_Y), this.track.get(MineimatorValue.ROT_Z));
    }

    /** Its place, turn and scale in the world, in units and in the axes of the project (X, depth, height). */
    public Matrix4d getMatrix()
    {
        return new Matrix4d(this.matrix);
    }

    /** Where its geometry is, in the axes of a model file and in units. */
    public Matrix4d getDrawnFileMatrix()
    {
        return MineimatorPlacement.toFile(this.getDrawn());
    }

    /** The half that moves with its bend, in the axes of a model file and in units. Without a bend, it is where the part is drawn. */
    Matrix4d getBentFileMatrix()
    {
        return this.getDrawnFileMatrix().mul(this.getFileBend());
    }

    /** What its bend does to the half that moves, in the axes of a model file and in units. */
    Matrix4d getFileBend()
    {
        if (!this.bends())
        {
            return new Matrix4d();
        }

        /* What hangs from a bend is measured from the joint, and the half from the part */
        Matrix4d back = this.createBend(new Vector3d()).invert();

        return MineimatorPlacement.toFile(this.createBend(this.bend).mul(back));
    }

    /** Whether its keyframes and the ones it takes it from say that it is shown at the frame. */
    public boolean isVisible()
    {
        return this.visible;
    }

    /** Whether it is drawn at the frame: an object can be hidden in the project without hiding what hangs from it. */
    public boolean isShown()
    {
        return this.visible && !this.timeline.hidden();
    }

    /** Red, green, blue and opacity (0 to 1) that multiply its texture. */
    public double[] getTint()
    {
        return new double[] {
            MineimatorMath.channel(this.multiply, 16) / 255D, MineimatorMath.channel(this.multiply, 8) / 255D, MineimatorMath.channel(this.multiply, 0) / 255D,
            Math.max(0D, Math.min(1D, this.alpha))
        };
    }

    /** Red, green and blue (0 to 1) that are added to its colors. What is only taken away has nothing like it here. */
    public double[] getAdded()
    {
        double[] added = new double[3];

        for (int i = 0; i < 3; i++)
        {
            added[i] = Math.max(0D, getDifference(this.add, this.subtract, 16 - i * 8));
        }

        return added;
    }

    /** Brightness that is added, contrast, degrees of the hue and how many times the saturation. */
    public double[] getShift()
    {
        double brightness = MineimatorMath.channel(this.shiftMultiply, 0) / 255D;

        return new double[] {
            /* The brightness of a color multiplies it: around the gray, that is a contrast and what it moves */
            getDifference(this.shiftAdd, this.shiftSubtract, 0) * brightness + (brightness - 1D) / 2D, brightness,
            getDifference(this.shiftAdd, this.shiftSubtract, 16) * 360D,
            Math.max(0D, (1D + getDifference(this.shiftAdd, this.shiftSubtract, 8)) * MineimatorMath.channel(this.shiftMultiply, 8) / 255D)
        };
    }

    private static double getDifference(int a, int b, int shift)
    {
        return (MineimatorMath.channel(a, shift) - MineimatorMath.channel(b, shift)) / 255D;
    }

    /** Red, green, blue and how much of them (0 to 1) covers its colors. */
    public double[] getMix()
    {
        return withAmount(this.mix, Math.max(0D, Math.min(1D, this.mixAmount)));
    }

    /** Red, green, blue and strength of the light around it. */
    public double[] getGlow(double strength)
    {
        return withAmount(this.glow, strength);
    }

    /** How much it shines by itself: 1 is as bright as at noon. */
    public double getEmission()
    {
        return Math.max(0D, this.emissive);
    }

    /** How bright the light of a lamp is: 1 is the usual one. */
    public double getLight()
    {
        int color = this.color(MineimatorValue.LIGHT_COLOR);
        int brightest = Math.max(MineimatorMath.channel(color, 16), Math.max(MineimatorMath.channel(color, 8), MineimatorMath.channel(color, 0)));

        return this.get(MineimatorValue.LIGHT_STRENGTH) * brightest / 255D;
    }

    private static double[] withAmount(int color, double amount)
    {
        return new double[] {MineimatorMath.channel(color, 16) / 255D, MineimatorMath.channel(color, 8) / 255D, MineimatorMath.channel(color, 0) / 255D, amount};
    }

    /** The id of the texture its keyframes give it or it takes from its parent, or {@code ""} for the one of its template. */
    public String getTexture()
    {
        for (MineimatorNode at = this; at != null; at = at.timeline.inherits("texture") ? at.parent : null)
        {
            String texture = at.text(MineimatorValue.TEXTURE_OBJ);

            if (!texture.isEmpty())
            {
                return texture;
            }
        }

        return "";
    }

    boolean bends()
    {
        return this.part != null && this.part.bend() != null;
    }

    /** The place its geometry is drawn from. */
    Matrix4d getDrawn()
    {
        return new Matrix4d(this.matrix).translate(-this.pivot.x, -this.pivot.y, -this.pivot.z);
    }

    /** The turn of the half that moves for some angles, from the axes of the part to the ones of what hangs from it. */
    Matrix4d createBend(Vector3d angles)
    {
        Vector3d turn = new Vector3d();
        Vector3d joint = new Vector3d();

        for (int i = 0; i < 3; i++)
        {
            int component = MineimatorAxes.toModel(i);

            if (this.part.bend().isEnabled(component) && angles.get(i) != 0D)
            {
                turn.setComponent(i, this.part.bend().limit(component, (float) angles.get(i)));
            }
        }

        joint.setComponent(MineimatorAxes.toModel(this.part.bend().axis), this.part.bend().offset);

        return MineimatorMath.build(joint, turn, new Vector3d(1D));
    }

    /** Where the part is in its model at rest, from the origin of the part that holds it. */
    static Matrix4d createRest(MineimatorRig.Part part)
    {
        return MineimatorMath.build(toProject(part.position()), toProject(part.rotation()), new Vector3d(1D));
    }

    static Vector3d toProject(Vector3f vector)
    {
        return new Vector3d(vector.x, vector.z, vector.y);
    }
}
