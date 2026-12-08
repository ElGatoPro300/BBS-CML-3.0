package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.model.Modifier;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What the limits of the colour shader ({@link ColorLimits}) leave out of a stack, read from the stored values of its modifiers so the editor can say it
 * before anything is drawn: the effects of the shader beyond its limit and the masks beyond the limit of an effect. The values that are keyed over time are
 * not read, so it is an estimate for an effect that is neutral only at some moments. Pure Java.
 */
public final class ColorLimitOverflow
{
    private static final ColorPassPlan.Kind[] SHADER_ORDER = {ColorPassPlan.Kind.TINT, ColorPassPlan.Kind.PAINT, ColorPassPlan.Kind.GRADE};

    private ColorLimitOverflow()
    {
    }

    /**
     * The effects the shader does not run, as the plan counts them: tints, then paints, then grades, each in stack order, and the effects that change
     * nothing do not take a place.
     *
     * @param shaderEffects how many effects the shader runs per form
     * @return the instance ids of the effects beyond that
     */
    public static Set<String> effectsBeyond(List<Modifier> stack, int shaderEffects)
    {
        Set<String> beyond = new HashSet<>();
        int count = 0;

        for (ColorPassPlan.Kind kind : SHADER_ORDER)
        {
            for (Modifier modifier : stack)
            {
                if (modifier instanceof ColorModifier color && active(color) && color.shaderKind() == kind && !color.isNeutral())
                {
                    count += 1;

                    if (count > shaderEffects)
                    {
                        beyond.add(modifier.instanceId.get());
                    }
                }
            }
        }

        return beyond;
    }

    /**
     * Whether a mask is beyond the limit of an effect: that many masks that come before it in the stack already point at the effect.
     *
     * @param masksPerEffect how many masks an effect may have
     */
    public static boolean maskBeyond(List<Modifier> stack, Modifier mask, String effectId, int masksPerEffect)
    {
        int before = 0;

        for (Modifier modifier : stack)
        {
            if (modifier == mask)
            {
                return before >= masksPerEffect;
            }

            if (modifier instanceof ColorMaskModifier other && active(modifier) && other.colorTargets.get().contains(effectId))
            {
                before += 1;
            }
        }

        return false;
    }

    private static boolean active(Modifier modifier)
    {
        return !modifier.isMuted() && modifier.enabled.get();
    }
}
