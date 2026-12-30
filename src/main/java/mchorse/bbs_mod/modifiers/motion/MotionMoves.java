package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleFunction;

/**
 * Which bones of a form went fast enough for a tolerance since each moment of its past. As in a smear, all that hangs from a bone is one thing with it, how fast a bone goes is seen from what the
 * form does as a whole, and what hangs from one that went fast went with it. The past is looked at bit by bit, and only as far as it is asked for. Zero-UI.
 */
public final class MotionMoves
{
    /** Ticks: how much of the past is worked out at once, when it is not that long. */
    private static final double PART = 1D;
    /** The most parts a past is looked at in. */
    private static final double MOST = 32D;

    private final DoubleFunction<MotionSource> past;
    private final MotionShape shape;
    private final boolean bodyParts;
    private final MotionSettings settings;
    private final boolean facing;
    private final Set<String> tops;
    private final double part;

    private final List<Double> ages = new ArrayList<>(List.of(0D));
    /** By bone, how much its fastest moment since each age counts, 0 to 1. */
    private final Map<String, List<Float>> counted = new HashMap<>();
    private int parts;

    /**
     * @param past      where the form comes from as it was some ticks ago
     * @param bodyParts whether what hangs from the bones is a part of them
     * @param settings  which motion counts, and from how much on
     * @param facing    whether the form always faces the camera
     * @param tops      the bones that are looked at by themselves, whatever they hang from: only they and what hangs from them count. {@link PieceReach#FORM} is the whole form
     * @param longest   how far back it can be asked for, in ticks
     */
    public MotionMoves(DoubleFunction<MotionSource> past, MotionShape shape, boolean bodyParts, MotionSettings settings, boolean facing, Set<String> tops, double longest)
    {
        this.past = past;
        this.shape = shape;
        this.bodyParts = bodyParts;
        this.settings = settings;
        this.facing = facing;
        this.tops = tops;
        this.part = Math.max(PART, longest / MOST);

        for (String bone : shape.names())
        {
            this.counted.put(bone, new ArrayList<>(List.of(0F)));
        }
    }

    public boolean knows(String bone)
    {
        return this.counted.containsKey(bone);
    }

    /**
     * @param bone one that is not known goes as the form
     * @param age  in ticks
     * @return how much its fastest moment since then counts, 0 to 1
     */
    public float since(String bone, double age)
    {
        if (!(age > 0D))
        {
            return 0F;
        }

        while (this.ages.get(this.ages.size() - 1) < age)
        {
            this.goBack();
        }

        List<Float> counted = this.counted.getOrDefault(bone, this.counted.get(PieceReach.FORM));
        int to = 1;

        while (this.ages.get(to) < age)
        {
            to += 1;
        }

        /* Nothing is known of a shorter time than the first one: what is closer than that counts as it does */
        if (to == 1)
        {
            return counted.get(1);
        }

        double from = this.ages.get(to - 1);
        float before = counted.get(to - 1);

        return before + (counted.get(to) - before) * (float) ((age - from) / (this.ages.get(to) - from));
    }

    /**
     * The step after the one the age falls in counts too. Where something stops at once is in the middle of a step, which is slower than it went by as much as it stood still in it: by that one alone
     * what follows it would come back before its time.
     *
     * @return how much the fastest moment since then of the bone that went the fastest counts, 0 to 1
     */
    public float fastest(double age)
    {
        if (!(age > 0D))
        {
            return 0F;
        }

        int to = 1;

        while (this.ages.size() <= to || this.ages.get(to) < age)
        {
            if (this.ages.size() <= to)
            {
                this.goBack();
            }
            else
            {
                to += 1;
            }
        }

        if (this.ages.size() == to + 1)
        {
            this.goBack();
        }

        float fastest = 0F;

        for (List<Float> counted : this.counted.values())
        {
            fastest = Math.max(fastest, counted.get(to + 1));
        }

        return fastest;
    }

    /** Works out one more part of the past. */
    private void goBack()
    {
        double start = this.parts * this.part;
        List<MotionSample> samples = this.past.apply(start).samples((float) this.part);
        MotionPath path = new MotionPath(samples, this.settings.frame(), this.settings.cutDistance(), this.facing);
        Map<String, List<GeometryPiece.Part>> hanging = this.shape.hanging(samples.get(0).bones(), this.bodyParts);
        Map<String, float[]> steps = new HashMap<>();
        Map<String, MotionPace> paces = new HashMap<>();

        for (String bone : this.counted.keySet())
        {
            steps.put(bone, this.stepsOf(bone, path, hanging, paces));
        }

        double known = start;

        /* What is held is known from further back than what was asked for */
        for (int step = 1; step <= path.end() && known < start + this.part; step++)
        {
            boolean last = step == path.end();

            known = Math.max(known, start + Math.min(this.part, last ? this.part : path.age(step)));
            this.add(known, steps, step, known >= start + this.part ? path.end() : step);
        }

        if (known < start + this.part)
        {
            this.add(start + this.part, steps, 1, 0);
        }

        this.parts += 1;
    }

    private void add(double age, Map<String, float[]> steps, int from, int to)
    {
        this.ages.add(age);

        for (Map.Entry<String, List<Float>> entry : this.counted.entrySet())
        {
            List<Float> counted = entry.getValue();
            float most = counted.get(counted.size() - 1);

            for (int step = from; step <= to; step++)
            {
                most = Math.max(most, steps.get(entry.getKey())[step]);
            }

            counted.add(most);
        }
    }

    /** @return how much each step of a bone counts, by itself or by the ones it hangs from */
    private float[] stepsOf(String bone, MotionPath path, Map<String, List<GeometryPiece.Part>> hanging, Map<String, MotionPace> paces)
    {
        float[] steps = new float[path.end() + 1];
        List<String> up = this.shape.up(bone);
        int top = 0;

        while (top < up.size() && !this.tops.contains(up.get(top)))
        {
            top += 1;
        }

        for (int i = 0; i <= top && top < up.size(); i++)
        {
            String above = up.get(top);
            boolean isTop = i == top;
            MotionPace pace = paces.computeIfAbsent(isTop ? null : above, (key) -> new MotionPace(isTop ? path : path.within(above), this.settings.tolerance()));
            List<GeometryPiece.Part> parts = hanging.getOrDefault(up.get(i), List.of());

            for (int step = 1; step < steps.length; step++)
            {
                steps[step] = Math.max(steps[step], pace.factor(parts, step - 1, step));
            }
        }

        return steps;
    }
}
