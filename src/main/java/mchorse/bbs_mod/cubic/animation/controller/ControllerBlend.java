package mchorse.bbs_mod.cubic.animation.controller;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.Map;
import java.util.TreeMap;

/**
 * How a state gives way to the next one. Bedrock writes either the seconds of a linear blend or a
 * curve of seconds to the weight the old state still has.
 */
public final class ControllerBlend
{
    public static final ControllerBlend NONE = new ControllerBlend(0F, new float[0], new float[0]);

    public final float duration;
    private final float[] times;
    private final float[] weights;

    public static ControllerBlend linear(float duration)
    {
        return duration > 0F ? new ControllerBlend(duration, new float[0], new float[0]) : NONE;
    }

    public static ControllerBlend fromData(BaseType data)
    {
        if (BaseType.isNumeric(data)) return linear(data.asNumeric().floatValue());
        if (data == null || !data.isMap()) return NONE;
        MapType map = data.asMap();
        TreeMap<Float, Float> keys = new TreeMap<>();
        for (String key : map.keys()) keys.put(Float.parseFloat(key), map.getFloat(key));
        if (keys.isEmpty() || keys.lastKey() <= 0F) return NONE;
        float[] times = new float[keys.size()];
        float[] weights = new float[keys.size()];
        int index = 0;
        for (Map.Entry<Float, Float> entry : keys.entrySet())
        {
            times[index] = entry.getKey();
            weights[index++] = entry.getValue();
        }
        return new ControllerBlend(keys.lastKey(), times, weights);
    }

    private ControllerBlend(float duration, float[] times, float[] weights)
    {
        this.duration = duration;
        this.times = times;
        this.weights = weights;
    }

    /** Weight of the new state, from 0 to 1. */
    public float factor(double elapsed)
    {
        if (this.duration <= 0F || elapsed >= this.duration) return 1F;
        if (this.times.length == 0) return (float) Math.max(0D, elapsed / this.duration);
        if (elapsed <= this.times[0]) return this.incoming(this.weights[0]);
        int next = 1;
        while (this.times[next] < elapsed) next++;
        float start = this.times[next - 1];
        float progress = (float) ((elapsed - start) / (this.times[next] - start));
        return this.incoming(this.weights[next - 1] + (this.weights[next] - this.weights[next - 1]) * progress);
    }

    private float incoming(float outgoing)
    {
        return Math.max(0F, Math.min(1F, 1F - outgoing));
    }
}
