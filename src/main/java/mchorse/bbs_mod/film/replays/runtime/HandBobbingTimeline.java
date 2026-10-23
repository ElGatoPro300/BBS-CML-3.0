package mchorse.bbs_mod.film.replays.runtime;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/** Deterministic vanilla walk reconstruction for recordings without bobbing metadata. */
public final class HandBobbingTimeline
{
    public record Motion(double x, double z, double speed, boolean walking, boolean discontinuous)
    {}

    public record Frame(float distance, float stride)
    {
        public static final Frame ZERO = new Frame(0F, 0F);
    }

    public record Transform(float x, float y, float roll, float pitch)
    {}

    private final List<Frame> frames = new ArrayList<>();

    public static Transform transform(Frame previous, Frame current, float transition)
    {
        return transform(previous, current, transition, 1F, 1F);
    }

    /**
     * @param intensity scales the amplitude of the bobbing, 1 is vanilla
     * @param frequency scales the speed of the bobbing, 1 is vanilla
     */
    public static Transform transform(Frame previous, Frame current, float transition, float intensity, float frequency)
    {
        float delta = Float.isFinite(transition) ? Math.max(0F, Math.min(1F, transition)) : 0F;
        float phase = -(current.distance() + (current.distance() - previous.distance()) * delta) * frequency;
        float stride = (previous.stride() + (current.stride() - previous.stride()) * delta) * intensity;
        double angle = phase * (float) Math.PI;
        float sin = (float) Math.sin(angle);
        float cos = (float) Math.cos(angle);

        return new Transform(sin * stride * 0.5F, -Math.abs(cos * stride),
            sin * stride * 3F, Math.abs((float) Math.cos(angle - 0.2F) * stride) * 5F);
    }

    public Frame sample(int tick, IntFunction<Motion> source)
    {
        int target = Math.max(0, tick);

        if (this.frames.isEmpty())
        {
            this.frames.add(Frame.ZERO);
        }

        while (this.frames.size() <= target)
        {
            int index = this.frames.size();
            Motion current = source.apply(index);
            Motion previous = source.apply(index - 1);
            Frame last = this.frames.get(index - 1);
            double distance = Math.hypot(current.x() - previous.x(), current.z() - previous.z());
            float step = Double.isFinite(distance) && distance <= 8D && !current.discontinuous() ? (float) distance * 0.6F : 0F;
            float speed = current.walking() && !current.discontinuous() && Double.isFinite(current.speed())
                ? (float) Math.max(0D, Math.min(0.1D, current.speed())) : 0F;

            this.frames.add(new Frame(last.distance() + step, last.stride() + (speed - last.stride()) * 0.4F));
        }

        return this.frames.get(target);
    }

    public void clear()
    {
        this.frames.clear();
    }
}
