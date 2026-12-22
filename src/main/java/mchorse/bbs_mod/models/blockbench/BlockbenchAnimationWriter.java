package mchorse.bbs_mod.models.blockbench;

import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.AnimationPart;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.math.molang.expressions.MolangExpression;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Writes the animations of a model as the ones of a Blockbench project. */
final class BlockbenchAnimationWriter
{
    private static final double TICKS = 20D;
    private static final int SNAPPING = 20;
    private static final double SAME_VALUE = 0.00001D;
    private static final String[] AXES = {"x", "y", "z"};
    /** The types of a keyframe, in the order they are tried. */
    private static final String[] TYPES = {"linear", "catmullrom", "step", "bezier"};

    private final Map<String, String> bones;
    /** How many segments had an interpolation that Blockbench does not have. */
    int sampled;
    /** How many channels have expressions whose keyframes could not be written as they are. */
    int approximated;

    /** @param bones the uuid of each bone, by its name */
    BlockbenchAnimationWriter(Map<String, String> bones)
    {
        this.bones = bones;
    }

    JsonObject write(Animation animation)
    {
        JsonObject object = new JsonObject();
        JsonObject animators = new JsonObject();

        object.addProperty("uuid", BlockbenchWriter.uuid("animation/" + animation.id));
        object.addProperty("name", animation.id);
        object.addProperty("loop", "loop");
        object.addProperty("override", false);
        object.add("length", BlockbenchWriter.number(animation.getLength()));
        object.addProperty("snapping", SNAPPING);

        for (Map.Entry<String, AnimationPart> entry : new TreeMap<>(animation.parts).entrySet())
        {
            String bone = this.bones.get(entry.getKey());

            if (bone == null)
            {
                continue;
            }

            AnimationPart part = entry.getValue();
            JsonArray keyframes = new JsonArray();
            String id = animation.id + "/" + entry.getKey();

            this.addChannel(keyframes, id, "position", 0D, part.x, part.y, part.z);
            this.addChannel(keyframes, id, "rotation", 0D, part.rx, part.ry, part.rz);
            this.addChannel(keyframes, id, "scale", 1D, part.sx, part.sy, part.sz);

            if (!keyframes.isEmpty())
            {
                JsonObject animator = new JsonObject();

                animator.addProperty("name", entry.getKey());
                animator.addProperty("type", "bone");
                animator.add("keyframes", keyframes);
                animators.add(bone, animator);
            }
        }

        object.add("animators", animators);

        return object;
    }

    private void addChannel(JsonArray keyframes, String id, String name, double rest, KeyframeChannel<MolangExpression> x, KeyframeChannel<MolangExpression> y, KeyframeChannel<MolangExpression> z)
    {
        List<BlockbenchCurve> axes = List.of(new BlockbenchCurve(x, rest), new BlockbenchCurve(y, rest), new BlockbenchCurve(z, rest));
        List<BlockbenchCurve> used = axes.stream().filter((axis) -> !axis.keys.isEmpty()).toList();

        if (used.isEmpty())
        {
            return;
        }

        List<KeyframeChannel<MolangExpression>> channels = List.of(x, y, z);
        String[] types = isAligned(used) ? findTypes(used.get(0).interps) : null;
        List<JsonObject> written;

        if (types != null)
        {
            written = this.writeKeys(axes, channels, used.get(0), types, rest);
        }
        else if (used.stream().allMatch((axis) -> axis.constant))
        {
            written = this.writeCurves(axes);
        }
        else
        {
            written = this.writeExpressions(axes, rest);
            this.approximated += 1;
        }

        for (int i = 0; i < written.size(); i++)
        {
            JsonObject keyframe = written.get(i);

            keyframe.addProperty("channel", name);
            keyframe.addProperty("uuid", BlockbenchWriter.uuid("keyframe/" + id + "/" + name + "/" + i));
            keyframe.addProperty("color", -1);

            if (name.equals("scale"))
            {
                keyframe.addProperty("uniform", false);
            }

            keyframes.add(keyframe);
        }
    }

    /** Whether all the axes have the same keyframes, and Blockbench can have them as they are. */
    private static boolean isAligned(List<BlockbenchCurve> axes)
    {
        BlockbenchCurve first = axes.get(0);

        for (BlockbenchCurve axis : axes)
        {
            if (!axis.exact || !axis.interps.equals(first.interps) || axis.keys.size() != first.keys.size())
            {
                return false;
            }

            for (int i = 0; i < axis.keys.size(); i++)
            {
                BlockbenchCurve.Key a = axis.keys.get(i);
                BlockbenchCurve.Key b = first.keys.get(i);

                if (a.split() != b.split() || Math.abs(a.time() - b.time()) >= BlockbenchCurve.SAME_TIME)
                {
                    return false;
                }
            }
        }

        return true;
    }

    /**
     * The types that give each segment its interpolation, or null when there are none: a line between two smooth
     * segments, for example, cannot be had, since a keyframe smooths both of its sides.
     */
    static String[] findTypes(List<IInterp> segments)
    {
        int count = segments.size() + 1;
        int[][] from = new int[count][TYPES.length];
        boolean[][] reached = new boolean[count][TYPES.length];

        for (int type = 0; type < TYPES.length; type++)
        {
            reached[0][type] = true;
        }

        for (int i = 1; i < count; i++)
        {
            for (int type = 0; type < TYPES.length; type++)
            {
                for (int previous = TYPES.length - 1; previous >= 0; previous--)
                {
                    if (reached[i - 1][previous] && gives(TYPES[previous], TYPES[type], segments.get(i - 1)))
                    {
                        reached[i][type] = true;
                        from[i][type] = previous;
                    }
                }
            }
        }

        for (int type = 0; type < TYPES.length; type++)
        {
            if (!reached[count - 1][type])
            {
                continue;
            }

            String[] types = new String[count];

            for (int i = count - 1, current = type; i >= 0; i--)
            {
                types[i] = TYPES[current];
                current = from[i][current];
            }

            return types;
        }

        return null;
    }

    private static boolean gives(String from, String to, IInterp interp)
    {
        if (from.equals("step"))
        {
            return interp == Interpolations.CONST;
        }

        if (from.equals("catmullrom") || to.equals("catmullrom"))
        {
            return interp == Interpolations.HERMITE;
        }

        if (from.equals("bezier") || to.equals("bezier"))
        {
            /* Blockbench forgets the handles of a keyframe that is not bezier */
            return interp == Interpolations.BEZIER && from.equals(to);
        }

        return interp == Interpolations.LINEAR;
    }

    private List<JsonObject> writeKeys(List<BlockbenchCurve> axes, List<KeyframeChannel<MolangExpression>> channels, BlockbenchCurve times, String[] types, double rest)
    {
        List<JsonObject> keyframes = new ArrayList<>();

        for (int i = 0; i < times.keys.size(); i++)
        {
            JsonObject before = new JsonObject();
            JsonObject after = new JsonObject();
            double time = times.keys.get(i).time();
            JsonObject keyframe = createKeyframe(time, types[i]);

            for (int axis = 0; axis < AXES.length; axis++)
            {
                BlockbenchCurve curve = axes.get(axis);
                BlockbenchCurve.Key key = curve.keys.isEmpty() ? null : curve.keys.get(i);

                addValue(before, AXES[axis], key == null ? null : key.pre(), rest);
                addValue(after, AXES[axis], key == null ? null : key.post(), rest);
            }

            addPoints(keyframe, before, after, times.keys.get(i).split());

            if (types[i].equals("bezier"))
            {
                addHandles(keyframe, axes, channels, time);
            }

            keyframes.add(keyframe);
        }

        return keyframes;
    }

    private static void addHandles(JsonObject keyframe, List<BlockbenchCurve> axes, List<KeyframeChannel<MolangExpression>> channels, double time)
    {
        double[][] handles = new double[4][AXES.length];

        for (int axis = 0; axis < AXES.length; axis++)
        {
            handles[0][axis] = -0.1D;
            handles[2][axis] = 0.1D;

            boolean first = true;

            for (Keyframe<MolangExpression> frame : axes.get(axis).keys.isEmpty() ? List.<Keyframe<MolangExpression>>of() : channels.get(axis).getKeyframes())
            {
                if (Math.abs(frame.getTick() - time) >= BlockbenchCurve.SAME_TIME)
                {
                    continue;
                }

                if (first)
                {
                    handles[0][axis] = -frame.lx / TICKS;
                    handles[1][axis] = frame.ly;
                    first = false;
                }

                handles[2][axis] = frame.rx / TICKS;
                handles[3][axis] = frame.ry;
            }
        }

        addHandles(keyframe, handles);
    }

    private static void addHandles(JsonObject keyframe, double[][] handles)
    {
        String[] names = {"bezier_left_time", "bezier_left_value", "bezier_right_time", "bezier_right_value"};

        keyframe.addProperty("bezier_linked", false);

        for (int i = 0; i < names.length; i++)
        {
            JsonArray values = new JsonArray();

            for (double value : handles[i])
            {
                values.add(BlockbenchWriter.number(value));
            }

            keyframe.add(names[i], values);
        }
    }

    /** Every keyframe of any axis has the three, and handles that keep the shape each axis had. */
    private List<JsonObject> writeCurves(List<BlockbenchCurve> axes)
    {
        List<Double> times = collectTimes(axes);
        List<JsonObject> keyframes = new ArrayList<>();
        BlockbenchCurve.Piece[][] pieces = new BlockbenchCurve.Piece[times.size() + 1][];
        boolean linear = true;

        for (int i = 1; i < times.size(); i++)
        {
            pieces[i] = new BlockbenchCurve.Piece[AXES.length];

            for (int axis = 0; axis < AXES.length; axis++)
            {
                pieces[i][axis] = axes.get(axis).getPiece(times.get(i - 1), times.get(i));
                linear &= pieces[i][axis].isLinear();
            }
        }

        for (BlockbenchCurve axis : axes)
        {
            this.sampled += axis.sampled;
        }

        for (int i = 0; i < times.size(); i++)
        {
            JsonObject keyframe = createKeyframe(times.get(i), linear ? "linear" : "bezier");
            JsonObject before = new JsonObject();
            JsonObject after = new JsonObject();
            double[][] handles = {{-0.1D, -0.1D, -0.1D}, new double[3], {0.1D, 0.1D, 0.1D}, new double[3]};

            for (int axis = 0; axis < AXES.length; axis++)
            {
                BlockbenchCurve.Key key = axes.get(axis).getKey(times.get(i));
                BlockbenchCurve.Piece left = pieces[i] == null ? null : pieces[i][axis];
                BlockbenchCurve.Piece right = pieces[i + 1] == null ? null : pieces[i + 1][axis];
                double pre = left == null ? axes.get(axis).getFirst() : left.values()[3];
                double post = right == null ? axes.get(axis).getLast() : right.values()[0];

                /* The value before the first keyframe is one that only a keyframe with two values has */
                if (left == null && key == null) pre = post;

                before.add(AXES[axis], BlockbenchWriter.number(pre));
                after.add(AXES[axis], BlockbenchWriter.number(post));

                if (left != null)
                {
                    handles[0][axis] = (left.times()[2] - left.times()[3]) / TICKS;
                    handles[1][axis] = left.values()[2] - left.values()[3];
                }

                if (right != null)
                {
                    handles[2][axis] = (right.times()[1] - right.times()[0]) / TICKS;
                    handles[3][axis] = right.values()[1] - right.values()[0];
                }
            }

            addPoints(keyframe, before, after, false);

            if (!linear)
            {
                addHandles(keyframe, handles);
            }

            keyframes.add(keyframe);
        }

        return keyframes;
    }

    /** The values of expressions are only known while they play, so an axis without a keyframe takes the one it had. */
    private List<JsonObject> writeExpressions(List<BlockbenchCurve> axes, double rest)
    {
        List<JsonObject> keyframes = new ArrayList<>();
        MolangExpression[] values = new MolangExpression[AXES.length];

        for (int axis = 0; axis < AXES.length; axis++)
        {
            values[axis] = axes.get(axis).keys.isEmpty() ? null : axes.get(axis).keys.get(0).pre();
        }

        for (double time : collectTimes(axes))
        {
            JsonObject before = new JsonObject();
            JsonObject after = new JsonObject();
            String type = "linear";

            for (int axis = 0; axis < AXES.length; axis++)
            {
                BlockbenchCurve curve = axes.get(axis);
                BlockbenchCurve.Key key = curve.getKey(time);
                int index = curve.keys.indexOf(key);

                addValue(before, AXES[axis], key == null ? values[axis] : key.pre(), rest);
                values[axis] = key == null ? values[axis] : key.post();
                addValue(after, AXES[axis], values[axis], rest);

                if (index > 0 && curve.interps.get(index - 1) == Interpolations.HERMITE) type = "catmullrom";
                if (index >= 0 && index < curve.interps.size() && curve.interps.get(index) == Interpolations.CONST) type = "step";
            }

            JsonObject keyframe = createKeyframe(time, type);

            addPoints(keyframe, before, after, false);
            keyframes.add(keyframe);
        }

        return keyframes;
    }

    private static List<Double> collectTimes(List<BlockbenchCurve> axes)
    {
        List<Double> all = new ArrayList<>();
        List<Double> times = new ArrayList<>();

        for (BlockbenchCurve axis : axes)
        {
            axis.keys.forEach((key) -> all.add(key.time()));
            axis.pieces.forEach((piece) -> all.add(piece.end()));
        }

        all.sort(null);

        for (double time : all)
        {
            if (times.isEmpty() || time - times.get(times.size() - 1) >= BlockbenchCurve.SAME_TIME)
            {
                times.add(time);
            }
        }

        return times;
    }

    private static JsonObject createKeyframe(double time, String type)
    {
        JsonObject keyframe = new JsonObject();

        keyframe.add("time", BlockbenchWriter.number(time / TICKS));
        keyframe.addProperty("interpolation", type);

        return keyframe;
    }

    private static void addPoints(JsonObject keyframe, JsonObject before, JsonObject after, boolean split)
    {
        JsonArray points = new JsonArray();

        points.add(before);

        if (split || !isSame(before, after))
        {
            points.add(after);
        }

        keyframe.add("data_points", points);
    }

    private static boolean isSame(JsonObject a, JsonObject b)
    {
        for (String axis : AXES)
        {
            boolean numbers = a.getAsJsonPrimitive(axis).isNumber() && b.getAsJsonPrimitive(axis).isNumber();

            if (numbers ? Math.abs(a.get(axis).getAsDouble() - b.get(axis).getAsDouble()) > SAME_VALUE : !a.get(axis).equals(b.get(axis)))
            {
                return false;
            }
        }

        return true;
    }

    private static void addValue(JsonObject point, String axis, MolangExpression value, double rest)
    {
        BaseType data = value == null ? null : value.toData();

        if (data != null && data.isString())
        {
            point.addProperty(axis, data.asString());
        }
        else
        {
            point.add(axis, BlockbenchWriter.number(data == null ? rest : data.asNumeric().doubleValue()));
        }
    }
}
