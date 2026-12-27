package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.runtime.ModifierStackWalk;

import org.joml.Matrix4f;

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
 * @param copy             what stands between the actor and the form for a copy of a Trail or an Array, or {@code null} for the form itself
 */
public record MotionScene(
    double now, double first, boolean evaluated, boolean film, ModifierKeyframeContext context, ModifierKeyframeMaps maps, ModifierStack contextModifiers, Copy copy
)
{
    /**
     * How a copy goes with the actor: it moves as the actor did at its moment, from the place the copy has around it.
     *
     * @param place from the root of the copy to the actor
     * @param still whether it stays where it was left while its pose goes on
     */
    public record Copy(Matrix4f place, boolean still)
    {
        MotionPast<ActorPlace> of(MotionPast<ActorPlace> actor, double now)
        {
            return (time, held) ->
            {
                ActorPlace at = this.still ? actor.at(now, true) : actor.at(time, held);

                return at == null ? null : new ActorPlace(at.position(), new Matrix4f(at.matrix()).mul(this.place));
            };
        }
    }

    public MotionScene(
        double now, double first, boolean evaluated, boolean film, ModifierKeyframeContext context, ModifierKeyframeMaps maps, ModifierStack contextModifiers
    )
    {
        this(now, first, evaluated, film, context, maps, contextModifiers, null);
    }

    /** A form that is drawn by itself, with nothing but what was drawn before to know its past. */
    public static MotionScene live(double now)
    {
        return new MotionScene(now, Double.NEGATIVE_INFINITY, false, false, ModifierKeyframeContext.FORM_DEFAULTS, null, null);
    }

    public MotionScene withPast(double first, boolean evaluated)
    {
        return new MotionScene(this.now, first, evaluated, this.film, this.context, this.maps, this.contextModifiers, this.copy);
    }

    /** The same at another moment. */
    public MotionScene at(double now)
    {
        return new MotionScene(now, this.first, this.evaluated, this.film, this.context, this.maps, this.contextModifiers, this.copy);
    }

    public MotionScene of(Copy copy)
    {
        return new MotionScene(this.now, this.first, this.evaluated, this.film, this.context, this.maps, this.contextModifiers, copy);
    }

    MotionHolds holds(Form form)
    {
        return new MotionHolds(ModifierStackWalk.timeline(form, this.contextModifiers, this.context, this.maps), this.now);
    }

    /** The most a Step Interpolation of the form can hold something back, in ticks. */
    float lag(Form form)
    {
        return this.holds(form).timeline().lagOf(TimeTarget.ANY, (float) this.now, null);
    }
}
