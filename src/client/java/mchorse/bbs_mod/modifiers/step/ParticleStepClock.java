package mchorse.bbs_mod.modifiers.step;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.LiveModifierClock;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;

import java.util.List;

/**
 * The stepped time of a particle form: when a Step Interpolation covers its Procedural group (the animation that is not keyed, which for
 * a particle effect is the simulation), the tick the held copy of the particles belongs to. The renderer takes a new copy whenever
 * this value changes. Reads the stack the way the other renderers do: the armed playback frame of a film or a state, or the form
 * defaults on the clock of the live form.
 */
public final class ParticleStepClock
{
    private ParticleStepClock()
    {}

    /** @return the stepped tick, or {@code NaN} when no active Step holds the form (the particles are drawn live) */
    public static float steppedTime(Form form)
    {
        if (form == null || !ModifiersFeatures.isEnabled() || !StepTimeline.hasStep(form.modifiers.getAllTyped()))
        {
            return Float.NaN;
        }

        ModifierPlaybackFrame frame = form.modifierPlayback;

        if (!frame.shouldApply(form))
        {
            return Float.NaN;
        }

        ModifierKeyframeContext context = ModifierKeyframeContext.FORM_DEFAULTS;
        ModifierKeyframeMaps maps = null;
        float tick = LiveModifierClock.now();
        List<Modifier> stack;

        if (frame.isExplicit())
        {
            context = frame.getContext();
            maps = frame.getMaps();
            tick = frame.getTick();
            stack = ModifierEvaluationOrder.merge(form.modifiers, frame.getContextModifiers());
        }
        else
        {
            stack = ModifierEvaluationOrder.merge(form.modifiers, null);
        }

        if (!StepTimeline.proceduralCovered(stack, context, maps, tick))
        {
            return Float.NaN;
        }

        return StepTimeline.proceduralTime(stack, null, context, maps, "", null, tick);
    }
}
