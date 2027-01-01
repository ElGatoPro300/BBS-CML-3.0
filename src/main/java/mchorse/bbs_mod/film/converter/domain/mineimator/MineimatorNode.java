package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.forms.path.PathCurve;
import mchorse.bbs_mod.models.mineimator.MineimatorAxes;
import mchorse.bbs_mod.models.mineimator.MineimatorRig;

import org.joml.Matrix4d;
import org.joml.Vector3d;
import org.joml.Vector3f;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** An object of the scene with where it is at the frame the scene is at. */
public final class MineimatorNode
{
    private static final Set<MineimatorValue> MULTIPLIED = EnumSet.of(
        MineimatorValue.SCA_X, MineimatorValue.SCA_Y, MineimatorValue.SCA_Z, MineimatorValue.ALPHA, MineimatorValue.VISIBLE,
        MineimatorValue.RGB_MUL, MineimatorValue.HSB_MUL, MineimatorValue.GLOW_COLOR,
        MineimatorValue.LIGHT_GOBO_SCALE_X, MineimatorValue.LIGHT_GOBO_SCALE_Y
    );

    /** What a shake, a wave or a visualizer needs to move something. */
    private static final Set<MineimatorValue> MODIFIERS = EnumSet.copyOf(Arrays.stream(MineimatorValue.values()).filter(MineimatorValue::isMoving).toList());

    /** The units light goes through what is as clear as it can be here. */
    private static final double SUBSURFACE = 8D;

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
    MineimatorLoudness loudness = MineimatorLoudness.SILENCE;
    /** The spring it moves with, once it has one. */
    private MineimatorPhysics physics;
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
    /** Its matrix before it copies anything or looks at something. */
    final Matrix4d free = new Matrix4d();
    /** The turn that makes it reach for its target, or {@code null} before the first time. */
    Matrix4d joint;
    double jointBend;
    /** The curve of a path, or {@code null}. */
    MineimatorPath path;
    /** The curve that was made a model, or {@code null}. */
    private MineimatorPath tube;
    /** When it is, since the start of the project. */
    double seconds;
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
    double metallic;
    double roughness = 1D;
    double subsurface;
    /** The ids of the pictures of its material and of its normals, {@code ""} when nothing says one. */
    String material = "";
    String normal = "";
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

    /** Whether it is the same in all the film, with the animation layers too. */
    public boolean isFixed(MineimatorValue value)
    {
        return this.track.isFixed(value) && this.layers.stream().allMatch((layer) -> layer.track.isFixed(value));
    }

    public boolean is(MineimatorValue value)
    {
        return this.get(value) > 0D;
    }

    public int color(MineimatorValue value)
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
    public MineimatorNode getTarget(MineimatorValue value)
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
    /** What its physics do to it, or {@code null} without them. */
    MineimatorPhysics getPhysics()
    {
        if (this.vector(MineimatorValue.MODIFIER_PHYSICS_STIFFNESS_X).lengthSquared() == 0D)
        {
            return null;
        }

        if (this.physics == null)
        {
            this.physics = new MineimatorPhysics();
        }

        return this.physics;
    }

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

    /** The same without what it copies or looks at. */
    public Matrix4d getFreeFileMatrix()
    {
        return this.toDrawnFile(this.free);
    }

    /** The same with one of its targets taken whole, and nothing that goes after it. */
    public Matrix4d getCopiedFileMatrix(MineimatorValue target)
    {
        return this.toDrawnFile(MineimatorCopies.apply(this, new Matrix4d(this.free), target));
    }

    private Matrix4d toDrawnFile(Matrix4d matrix)
    {
        return MineimatorPlacement.toFile(matrix.translate(-this.pivot.x, -this.pivot.y, -this.pivot.z, new Matrix4d()));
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

    /** How smooth it is, how much of a metal, how much light goes through it and how much it shines (0 to 1). */
    public double[] getSurface()
    {
        return new double[] {
            /* The squares of what a texture pack says */
            1D - Math.sqrt(Math.max(0D, Math.min(1D, this.roughness))), Math.max(0D, Math.min(1D, this.metallic)),
            Math.max(0D, Math.min(1D, this.subsurface / SUBSURFACE)), Math.min(1D, this.getEmission())
        };
    }

    /** How much of its picture of normals is seen. */
    public double getNormalStrength()
    {
        return Math.max(0D, this.get(MineimatorValue.NORMAL_STRENGTH));
    }

    /** The pictures it wears at the frame, {@code ""} for the ones of its template. */
    public MineimatorPictures getPictures()
    {
        return new MineimatorPictures(this.getTexture(), this.material, this.normal);
    }

    /** The frame of the keyframe it is at: what a video counts from. */
    public double getKeyframeFrame()
    {
        return this.track.getStart();
    }

    /** Whether it gets to that keyframe at this frame. */
    public boolean isAtKeyframe()
    {
        return this.track.isAtKeyframe();
    }

    /** Where what attracts its particles is, in units and in the axes of the project, or {@code null}. */
    public Vector3d getAttractor()
    {
        MineimatorNode target = this.getTarget(MineimatorValue.ATTRACTOR);

        /* One along a path is another thing */
        return target == null || target.timeline.is("path") ? null : target.getPosition();
    }

    /** Red, green and blue of one of its values, and a whole opacity. */
    public double[] getColor(MineimatorValue value)
    {
        return withAmount(this.color(value), 1D);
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

    /** Whether it is a path that is seen: only as it is at the frame, if its points move. */
    public boolean isTube()
    {
        return this.timeline.is("path") && !MineimatorTubes.getKind(this.getPathSettings()).isEmpty();
    }

    /** What a path shows, as the text of an OBJ model, or {@code null} when it has no curve. */
    public String createTube()
    {
        this.tube = this.path;

        return this.path == null ? null : MineimatorTubes.createObj(this.path, this.getPathSettings());
    }

    /** Whether the curve of a path is not the one it was made a model of. */
    public boolean isTubeMoved()
    {
        return this.isTube() && this.path != this.tube;
    }

    /** The objects that are the points of a path, in its order. */
    public List<MineimatorNode> getPathNodes()
    {
        return this.children.stream().filter((node) -> node.timeline.is("pathpoint")).toList();
    }

    /** The points of the curve of a path, as the form of a path has them: five numbers for each one, in blocks and degrees. {@code null} without a curve. */
    public double[] getPathPoints()
    {
        if (this.path == null)
        {
            return null;
        }

        float[][] control = this.path.getControl();
        double[] points = new double[control.length * 5];

        for (int i = 0; i < control.length; i++)
        {
            float[] point = control[i];

            points[i * 5] = point[0] / MineimatorPlacement.BLOCK;
            points[i * 5 + 1] = point[2] / MineimatorPlacement.BLOCK;
            points[i * 5 + 2] = point[1] / MineimatorPlacement.BLOCK;
            /* The axes are swapped, and with them the side it turns to */
            points[i * 5 + 3] = -point[PathCurve.ANGLE];
            points[i * 5 + 4] = point[PathCurve.SCALE];
        }

        return points;
    }

    /** How far along the path it follows it is, from 0 to 1. */
    public double getPathProgress()
    {
        MineimatorNode followed = this.getTarget(MineimatorValue.PATH_OBJ);

        return followed == null || followed.path == null ? 0D : followed.path.getProgress(this.get(MineimatorValue.PATH_OFFSET));
    }

    /** Where it would be without what it copies from others, in units and in the axes of the project. */
    public Vector3d getOwnPlace()
    {
        return this.unsolved.getTranslation(new Vector3d());
    }

    /** How loud what its visualizer listens to is. */
    public double getLoudness()
    {
        MineimatorNode audio = this.getTarget(MineimatorValue.MODIFIER_VISUALIZER_AUDIO_OBJ);

        return audio == null ? 0D : this.loudness.at(audio.timeline, this.seconds, this.get(MineimatorValue.MODIFIER_VISUALIZER_SMOOTHING));
    }

    /** What a value is all the time, or {@code null} when it changes or something else changes it. */
    public Object getConstant(MineimatorValue value)
    {
        Object constant = this.timeline.defaults().getOrDefault(value, value.fallback);

        for (int i = 0; i < this.timeline.keyframes().size(); i++)
        {
            Object at = this.timeline.get(this.timeline.keyframes().get(i), value);

            if (i > 0 && !Objects.equals(constant, at))
            {
                return null;
            }

            constant = at;
        }

        return this.layers.isEmpty() ? constant : null;
    }

    /** The object that a value says all the time, or {@code null}. */
    public MineimatorNode getConstantTarget(MineimatorValue value)
    {
        return this.getConstant(value) instanceof String id ? this.scene.get(id) : null;
    }

    /** Every object that a value says at some moment. */
    public Set<MineimatorNode> getTargets(MineimatorValue value)
    {
        Set<MineimatorNode> targets = new LinkedHashSet<>();
        List<MineimatorNode> nodes = new ArrayList<>(this.layers);

        nodes.add(0, this);

        for (MineimatorNode node : nodes)
        {
            List<Object> ids = new ArrayList<>(List.of(node.timeline.defaults().getOrDefault(value, "")));

            node.timeline.keyframes().forEach((keyframe) -> ids.add(node.timeline.get(keyframe, value)));
            ids.stream().filter(String.class::isInstance).map(this.scene::get).filter(Objects::nonNull).forEach(targets::add);
        }

        return targets;
    }

    /** Three numbers that never change, or {@code null}. */
    public Vector3d getConstantVector(MineimatorValue x)
    {
        Vector3d vector = new Vector3d();

        for (int i = 0; i < 3; i++)
        {
            if (!(this.getConstant(x.axis(i)) instanceof Number number))
            {
                return null;
            }

            vector.setComponent(i, number.doubleValue());
        }

        return vector;
    }

    public JsonObject getPathSettings()
    {
        return MineimatorProjectReader.object(this.timeline.data(), "path");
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
