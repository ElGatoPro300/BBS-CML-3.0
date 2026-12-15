package mchorse.bbs_mod.cubic.animation.gecko.model;

import mchorse.bbs_mod.utils.MathUtils;

import java.util.EnumMap;
import java.util.Map;

/** The weight of every state of one entity, which moves toward its target a bit each frame. */
public class GeckoStateBlend
{
    private final Map<GeckoAnimationState, Float> weights = new EnumMap<>(GeckoAnimationState.class);

    public GeckoStateBlend()
    {
        for (GeckoAnimationState state : GeckoAnimationState.values())
        {
            this.weights.put(state, 0F);
        }
    }

    public void blendTo(Map<GeckoAnimationState, Float> targets, float factor)
    {
        float clamped = MathUtils.clamp(factor, 0F, 1F);

        for (GeckoAnimationState state : GeckoAnimationState.values())
        {
            float current = this.weights.get(state);
            float target = MathUtils.clamp(targets.getOrDefault(state, 0F), 0F, 1F);

            this.weights.put(state, MathUtils.clamp(current + (target - current) * clamped, 0F, 1F));
        }
    }

    public Map<GeckoAnimationState, Float> weights()
    {
        return this.weights;
    }
}
