package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.models.mineimator.MineimatorAxes;
import mchorse.bbs_mod.models.mineimator.MineimatorRig;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

/** Keyframes of a model as the file of Mine-imator that has only keyframes ({@code .miframes}), of the format of today. */
public final class MineimatorFramesWriter
{
    private static final double TICKS = 20D;
    /** How many frames for each second a file can have: the first ones are what projects have. */
    private static final double[] TEMPOS = {TICKS, 24D, 25D, 30D, 40D, 50D, 60D, 100D, 120D};
    /** How far from a frame a tick with decimals can be to be of it. */
    private static final double WHOLE = 0.002D;
    private static final int STEPS = 4;
    /** What goes from one keyframe to the next one less than this away from the pose is the same movement. */
    private static final double[] TOLERANCE = {
        0.04D, 0.04D, 0.04D, 0.5D, 0.5D, 0.5D, 0.005D, 0.005D, 0.005D, 0.5D, 0.5D, 0.5D, 0.006D, 0.006D, 0.006D, 0.006D, 0.006D, 0.001D
    };
    private static final MineimatorValue[] VECTORS = {MineimatorValue.POS_X, MineimatorValue.ROT_X, MineimatorValue.SCA_X, MineimatorValue.BEND_ANGLE_X};
    private static final double[] PLAIN = {1D, 1D, 1D, 1D, 0D, 1D};

    private record Key(double tick, double[] value, MineimatorEasing easing)
    {}

    private final MineimatorRig rig;
    private final MineimatorUnsolver unsolver;
    private final Function<Float, Map<String, PoseTransform>> poses;
    private final Map<String, List<Key>> parts = new TreeMap<>();

    /** @param poses the bones of the model that are not at rest, at a tick */
    public MineimatorFramesWriter(MineimatorRig rig, MineimatorUnsolver unsolver, Function<Float, Map<String, PoseTransform>> poses)
    {
        this.rig = rig;
        this.unsolver = unsolver;
        this.poses = poses;
    }

    /**
     * Adds the keyframes of a part. Between the ones whose movement Mine-imator would not do the same way, there is one for
     * each tick.
     *
     * @param moments when they are, with how each one goes to the next one
     */
    public void add(String part, TreeMap<Float, MineimatorEasing> moments)
    {
        List<Key> keys = new ArrayList<>();
        double[] value = this.solve(part, moments.firstKey(), null);

        for (Map.Entry<Float, MineimatorEasing> moment : moments.entrySet())
        {
            Float next = moments.higherKey(moment.getKey());

            if (next == null)
            {
                keys.add(new Key(moment.getKey(), value, moment.getValue()));

                break;
            }

            List<Key> way = this.walk(part, moment.getKey(), next, value);

            if (isLike(way, moment.getValue()))
            {
                keys.add(new Key(moment.getKey(), value, moment.getValue()));
            }
            else
            {
                addWay(keys, way);
            }

            value = way.get(way.size() - 1).value;
        }

        this.parts.put(part, keys);
    }

    private double[] solve(String part, float tick, double[] previous)
    {
        return this.unsolver.solve(part, this.poses.apply(tick), previous);
    }

    /** What the part is at every tick between two moments, both included. */
    private List<Key> walk(String part, float from, float to, double[] first)
    {
        List<Key> way = new ArrayList<>();
        double[] value = first;

        way.add(new Key(from, first, MineimatorEasing.LINEAR));

        for (float tick = from + 1F; tick < to; tick++)
        {
            value = this.follow(part, tick - 1F, tick, value);
            way.add(new Key(tick, value, MineimatorEasing.LINEAR));
        }

        way.add(new Key(to, this.follow(part, way.size() + from - 1F, to, value), MineimatorEasing.LINEAR));

        return way;
    }

    /** What the part is at a moment, seen from one before in small steps: a fast turn could be one the other way. */
    private double[] follow(String part, float from, float to, double[] value)
    {
        for (int i = 1; i <= STEPS; i++)
        {
            value = this.solve(part, from + (to - from) * i / STEPS, value);
        }

        return value;
    }

    private static boolean isLike(List<Key> way, MineimatorEasing easing)
    {
        Key first = way.get(0);
        Key last = way.get(way.size() - 1);

        for (Key key : way.subList(1, way.size() - 1))
        {
            double x = easing.at((key.tick - first.tick) / (last.tick - first.tick));

            for (int i = 0; i < key.value.length; i++)
            {
                double expected = i == MineimatorUnsolver.VISIBLE ? first.value[i] : first.value[i] + (last.value[i] - first.value[i]) * x;

                if (Math.abs(expected - key.value[i]) > TOLERANCE[i])
                {
                    return false;
                }
            }
        }

        return true;
    }

    /** Adds all but the last one, and leaves out the ones where nothing changes. */
    private static void addWay(List<Key> keys, List<Key> way)
    {
        for (int i = 0; i < way.size() - 1; i++)
        {
            Key key = way.get(i);

            if (i == 0 || !Arrays.equals(key.value, way.get(i - 1).value) || !Arrays.equals(key.value, way.get(i + 1).value))
            {
                keys.add(key);
            }
        }
    }

    public boolean isEmpty()
    {
        return this.parts.isEmpty();
    }

    /** The text of the file. */
    public String write()
    {
        double first = this.parts.values().stream().mapToDouble((keys) -> keys.get(0).tick).min().orElse(0D);
        double last = this.parts.values().stream().mapToDouble((keys) -> keys.get(keys.size() - 1).tick).max().orElse(0D);
        JsonObject root = new JsonObject();
        JsonArray keyframes = new JsonArray();

        double tempo = this.findTempo(first);

        root.addProperty("format", MineimatorProjectReader.FORMAT);
        root.addProperty("created_in", "BBS CML");
        root.addProperty("is_model", true);
        root.addProperty("tempo", number(tempo));
        root.addProperty("length", toFrame(last - first, tempo));

        this.parts.forEach((part, keys) ->
        {
            boolean[] looks = findLooks(keys);

            for (Key key : keys)
            {
                JsonObject keyframe = new JsonObject();

                keyframe.addProperty("position", toFrame(key.tick - first, tempo));
                keyframe.addProperty("part_name", part);
                keyframe.add("values", this.createValues(part, key, looks));
                keyframes.add(keyframe);
            }
        });

        root.add("keyframes", keyframes);

        return new GsonBuilder().setPrettyPrinting().create().toJson(root);
    }

    /** The first tempo whose frames are where all the keyframes are, for none to be between two of them. */
    private double findTempo(double first)
    {
        for (double tempo : TEMPOS)
        {
            if (this.parts.values().stream().flatMap(List::stream).allMatch((key) -> isWhole((key.tick - first) * tempo / TICKS)))
            {
                return tempo;
            }
        }

        return TICKS;
    }

    private static boolean isWhole(double frame)
    {
        return Math.abs(frame - Math.rint(frame)) < WHOLE;
    }

    private static Number toFrame(double ticks, double tempo)
    {
        double frame = ticks * tempo / TICKS;

        return number(isWhole(frame) ? Math.rint(frame) : frame);
    }

    /** Which looks of a part are not the ones it has by itself, at any of its keyframes. */
    private static boolean[] findLooks(List<Key> keys)
    {
        boolean[] looks = new boolean[PLAIN.length];

        for (Key key : keys)
        {
            for (int i = 0; i < looks.length; i++)
            {
                looks[i] |= key.value[MineimatorUnsolver.ALPHA + i] != PLAIN[i];
            }
        }

        return looks;
    }

    private JsonObject createValues(String part, Key key, boolean[] looks)
    {
        JsonObject values = new JsonObject();
        MineimatorRig.Part own = this.rig.parts().get(part);

        for (int i = 0; i < MineimatorUnsolver.ALPHA; i++)
        {
            /* The place, the turn and the scale of a part may be others by default, so all are said */
            if (i < MineimatorUnsolver.BEND || own.bend() != null && own.bend().isEnabled(MineimatorAxes.toModel(i % 3)))
            {
                values.addProperty(VECTORS[i / 3].axis(i % 3).name(), number(key.value[i]));
            }
        }

        if (looks[0])
        {
            values.addProperty(MineimatorValue.ALPHA.name(), number(key.value[MineimatorUnsolver.ALPHA]));
        }

        if (looks[1] || looks[2] || looks[3])
        {
            values.addProperty(MineimatorValue.RGB_MUL.name(), String.format(Locale.ROOT, "#%02X%02X%02X", channel(key, 0), channel(key, 1), channel(key, 2)));
        }

        if (looks[4])
        {
            values.addProperty(MineimatorValue.EMISSIVE.name(), number(key.value[MineimatorUnsolver.EMISSION]));
        }

        if (looks[5])
        {
            values.addProperty(MineimatorValue.VISIBLE.name(), key.value[MineimatorUnsolver.VISIBLE] > 0D);
        }

        key.easing.write(values);

        return values;
    }

    private static int channel(Key key, int index)
    {
        return (int) Math.round(Math.max(0D, Math.min(1D, key.value[MineimatorUnsolver.COLOR + index])) * 255D);
    }

    /** A number without the noise of the calculations, and without decimals when it has none. */
    static Number number(double value)
    {
        double rounded = Math.round(value * 100000D) / 100000D;

        return rounded == Math.rint(rounded) ? (Number) (long) rounded : (Number) rounded;
    }
}
