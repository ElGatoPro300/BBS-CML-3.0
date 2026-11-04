package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.utils.MathUtils;

import java.util.LinkedHashMap;
import java.util.Map;

/** Engine-independent transition clock. Interrupted blends retain every contributing source. */
public final class AnimationBlend<T>
{
    private final Map<T, Float> sources = new LinkedHashMap<>();
    private T target;
    private float elapsed;
    private float duration;
    private boolean smooth;

    public void transition(T target, float duration, boolean smooth)
    {
        Map<T, Float> current = this.weights(0F);
        this.sources.clear();
        this.sources.putAll(current);
        this.target = target;
        this.elapsed = 0F;
        this.duration = Float.isFinite(duration) ? Math.max(0F, duration) : 0F;
        this.smooth = smooth;
    }

    public void update()
    {
        this.elapsed = Math.min(this.elapsed + 1F, this.duration);
        if (this.elapsed >= this.duration)
        {
            this.sources.clear();
        }
    }

    public Map<T, Float> weights(float partialTick)
    {
        float factor = this.duration <= 0F ? 1F
            : MathUtils.clamp((this.elapsed + partialTick) / this.duration, 0F, 1F);
        if (this.smooth)
        {
            factor = factor * factor * (3F - 2F * factor);
        }
        Map<T, Float> result = new LinkedHashMap<>();
        for (Map.Entry<T, Float> entry : this.sources.entrySet())
        {
            float weight = entry.getValue() * (1F - factor);
            if (weight > 0.000001F)
            {
                result.put(entry.getKey(), weight);
            }
        }
        if (this.target != null && factor > 0F)
        {
            result.merge(this.target, factor, Float::sum);
        }
        return result;
    }

    public void clear()
    {
        this.sources.clear();
        this.target = null;
        this.duration = 0F;
        this.elapsed = 0F;
    }
}
