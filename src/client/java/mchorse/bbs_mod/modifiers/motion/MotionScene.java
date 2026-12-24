package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.runtime.ModifierStackWalk;

/**
 * The draw of an actor whose motion is asked for: which moment it is, and what is held then.
 *
 * @param now              the moment that is drawn, in the clock of the host
 * @param first            the moment the past starts at
 * @param evaluated        whether the past is the one that was worked out, and not the one that was drawn
 * @param film             whether the actor is moved by a film, once in a tick
 * @param context          with the keys and the stack of the host, what the modifiers are evaluated with
 * @param maps             {@code null} for none
 * @param contextModifiers {@code null} for none
 */
public record MotionScene(
    double now, double first, boolean evaluated, boolean film, ModifierKeyframeContext context, ModifierKeyframeMaps maps, ModifierStack contextModifiers
)
{
    /** A form that is drawn by itself, with nothing but what was drawn before to know its past. */
    public static MotionScene live(double now)
    {
        return new MotionScene(now, Double.NEGATIVE_INFINITY, false, false, ModifierKeyframeContext.FORM_DEFAULTS, null, null);
    }

    public MotionScene withPast(double first, boolean evaluated)
    {
        return new MotionScene(this.now, first, evaluated, this.film, this.context, this.maps, this.contextModifiers);
    }

    MotionHolds holds(Form form)
    {
        return new MotionHolds(ModifierStackWalk.timeline(form, this.contextModifiers, this.context, this.maps), this.now);
    }

    /** The most a Step Interpolation of the form can hold something back, in ticks. */
    float lag(Form root)
    {
        return this.holds(root).timeline().lagOf(TimeTarget.ANY, (float) this.now, null);
    }
}
