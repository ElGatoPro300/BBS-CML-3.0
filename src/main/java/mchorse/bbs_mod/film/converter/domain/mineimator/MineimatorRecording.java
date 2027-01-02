package mchorse.bbs_mod.film.converter.domain.mineimator;

import org.joml.Matrix4d;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** What a track is at every frame of the project, and the keyframes that come out of it. */
public final class MineimatorRecording
{
    private static final double TURN = Math.toRadians(0.5D);
    private static final double PLACE = 0.0025D;
    private static final double SCALE = 0.005D;
    private static final double COLOR = 0.006D;
    private static final double HOLD = 0.001D;

    /** A place in blocks, three angles in radians and a scale. */
    static final MineimatorFitter.Shape TRANSFORM = new MineimatorFitter.Shape(new double[] {PLACE, PLACE, PLACE, TURN, TURN, TURN, SCALE, SCALE, SCALE}, 3, 9);
    /** The same with the place in pixels, the bend in degrees, a color (red, green, blue, alpha), whether it is shown and its texture. */
    static final MineimatorFitter.Shape BONE = new MineimatorFitter.Shape(new double[] {
        0.04D, 0.04D, 0.04D, TURN, TURN, TURN, SCALE, SCALE, SCALE, 0.5D, 0.5D, 0.5D, COLOR, COLOR, COLOR, COLOR, COLOR, HOLD, HOLD
    }, 3, 17);
    static final MineimatorFitter.Shape TINT = new MineimatorFitter.Shape(new double[] {COLOR, COLOR, COLOR, COLOR}, -1, 4);
    static final MineimatorFitter.Shape CHOICE = new MineimatorFitter.Shape(new double[] {HOLD}, -1, 0);

    /** @param frame since the start of the recording, or of the part that was asked for */
    public record Key(int frame, double[] value, MineimatorEasing easing)
    {}

    private final MineimatorNode node;
    private final MineimatorFitter.Shape shape;
    private final List<double[]> values = new ArrayList<>();

    /** @param node whose keyframes stay as long as they say what the track is */
    MineimatorRecording(MineimatorNode node, MineimatorFitter.Shape shape)
    {
        this.node = node;
        this.shape = shape;
    }

    /** The place, turn and scale of an object. */
    public static MineimatorRecording ofPlace(MineimatorNode node)
    {
        return new MineimatorRecording(node, TRANSFORM);
    }

    public static MineimatorRecording ofTint(MineimatorNode node)
    {
        return new MineimatorRecording(node, TINT);
    }

    /** Something that changes at once: a flag, a place in a list. */
    public static MineimatorRecording ofChoice(MineimatorNode node)
    {
        return new MineimatorRecording(node, CHOICE);
    }

    /** Where something is from what it follows here. That can be somewhat off, or what Mine-imator rounds would take a keyframe at every frame. */
    public static MineimatorRecording ofFollowed(MineimatorNode node)
    {
        double turn = Math.toRadians(3D);

        return new MineimatorRecording(node, new MineimatorFitter.Shape(new double[] {0.06D, 0.06D, 0.06D, turn, turn, turn, 0.02D, 0.02D, 0.02D}, 3, 9));
    }

    /** A point of a path: its place, its angle and its scale. */
    public static MineimatorRecording ofPoint(MineimatorNode node)
    {
        return new MineimatorRecording(node, new MineimatorFitter.Shape(new double[] {PLACE, PLACE, PLACE, 0.5D, SCALE}, -1, 5));
    }

    /** Any amount that goes from one keyframe to the next. */
    public static MineimatorRecording ofNumber(MineimatorNode node, double tolerance)
    {
        return new MineimatorRecording(node, new MineimatorFitter.Shape(new double[] {tolerance}, -1, 1));
    }

    /** What it is at the last frame of now, or {@code null}. */
    public double[] getLast()
    {
        return this.values.isEmpty() ? null : this.values.get(this.values.size() - 1);
    }

    double[] create()
    {
        return new double[this.shape.tolerance().length];
    }

    public void add(double... value)
    {
        double[] last = this.getLast();

        /* Most tracks are still: one array is enough for all of it */
        this.values.add(last != null && Arrays.equals(last, value) ? last : value);
    }

    /** @return whether the place could be said without a skew */
    public boolean addPlace(Matrix4d blocks)
    {
        double[] value = this.create();
        boolean straight = MineimatorPlacement.write(blocks, value, this.getLast());

        this.add(value);

        return straight;
    }

    /** Whether both are the same at every frame. */
    public boolean isLike(MineimatorRecording recording)
    {
        for (int i = 0; i < this.values.size(); i++)
        {
            double[] value = this.values.get(i);
            double[] other = recording.values.get(i);

            if (value != other && !Arrays.equals(value, other))
            {
                return false;
            }
        }

        return true;
    }

    public double[] getFirst()
    {
        return this.values.get(0);
    }

    public List<Key> getKeys()
    {
        return this.getKeys(0, this.values.size() - 1);
    }

    /** The keyframes of a part of the recording; a track that never moves has one. */
    public List<Key> getKeys(int from, int to)
    {
        Set<MineimatorNode> influences = new LinkedHashSet<>();

        collect(this.node, influences);

        Set<Integer> jumps = new HashSet<>();
        TreeMap<Double, MineimatorKeyframe> all = new TreeMap<>();

        for (MineimatorNode influence : influences)
        {
            addJumps(influence.timeline.keyframes(), from, jumps);

            for (MineimatorKeyframe keyframe : influence.timeline.keyframes())
            {
                all.putIfAbsent(keyframe.frame() - from, keyframe);
            }
        }

        List<double[]> part = this.values.subList(from, to + 1);
        List<MineimatorFitter.Key> own = MineimatorFitter.fit(part, shift(this.node.timeline.keyframes(), from), jumps, this.shape);

        /* What moves it may be a parent or the target it follows, whose keyframes can say it with fewer */
        if (influences.size() > 1 && own.size() > 1)
        {
            List<MineimatorFitter.Key> others = MineimatorFitter.fit(part, shift(List.copyOf(all.values()), from), jumps, this.shape);

            own = others.size() < own.size() ? others : own;
        }

        return own.stream().map((key) -> new Key(key.frame(), key.value(), key.easing())).toList();
    }

    /** What the track will be at a frame with those keyframes, which are in their order. */
    public double[] at(List<Key> keys, int frame)
    {
        int next = 0;

        while (next < keys.size() && keys.get(next).frame() <= frame)
        {
            next += 1;
        }

        Key from = keys.get(Math.max(0, next - 1));

        if (next == 0 || next == keys.size())
        {
            return from.value();
        }

        Key to = keys.get(next);
        double way = from.easing().at((frame - from.frame()) / (double) (to.frame() - from.frame()));
        double[] value = from.value().clone();

        for (int i = 0; i < Math.min(value.length, this.shape.hold()); i++)
        {
            value[i] += (to.value()[i] - value[i]) * way;
        }

        return value;
    }

    private static List<MineimatorKeyframe> shift(List<MineimatorKeyframe> keyframes, int from)
    {
        return from == 0 ? keyframes : keyframes.stream().map((keyframe) -> new MineimatorKeyframe(keyframe.frame() - from, Map.of(), keyframe.easing())).toList();
    }

    /** The object, everything it hangs from and everything it points at. */
    private static void collect(MineimatorNode node, Set<MineimatorNode> nodes)
    {
        if (node == null || !nodes.add(node))
        {
            return;
        }

        collect(node.parent, nodes);
        nodes.addAll(node.layers);
        collect(node.twin, nodes);

        if (node.timeline.is("path"))
        {
            nodes.addAll(node.children);
        }

        for (MineimatorNode target : node.targets)
        {
            collect(target, nodes);
        }
    }

    private static void addJumps(List<MineimatorKeyframe> keyframes, int from, Set<Integer> jumps)
    {
        for (int i = 1; i < keyframes.size(); i++)
        {
            MineimatorKeyframe a = keyframes.get(i - 1);
            MineimatorKeyframe b = keyframes.get(i);

            if (a.easing().isInstant() || !a.getChoices().equals(b.getChoices()))
            {
                jumps.add((int) Math.ceil(b.frame()) - from);
            }
        }
    }
}
