package mchorse.bbs_mod.modifiers.step;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.LiveModifierClock;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;
import mchorse.bbs_mod.modifiers.runtime.ModifierStackWalk;
import mchorse.bbs_mod.modifiers.runtime.ModifierTimeline;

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
        if (form == null || !ModifiersFeatures.isEnabled())
        {
            return Float.NaN;
        }

        ModifierPlaybackFrame frame = form.modifierPlayback;

        if (!frame.shouldApply(form))
        {
            return Float.NaN;
        }

        boolean armed = frame.isExplicit();

        ModifierStackWalk.prepare(form);

        float tick = armed ? frame.getTick() : LiveModifierClock.now();
        ModifierTimeline timeline = armed
            ? ModifierStackWalk.timeline(form, frame.getContextModifiers(), frame.getContext(), frame.getMaps())
            : ModifierStackWalk.timeline(form, null, ModifierKeyframeContext.FORM_DEFAULTS, null);

        return timeline.covers(TimeTarget.PROCEDURAL, tick) ? timeline.timeOf(TimeTarget.PROCEDURAL, tick) : Float.NaN;
    }
}
