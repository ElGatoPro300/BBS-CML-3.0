package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.effects.ITimeModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.overrides.ModifierOwnTime;

import java.util.List;

/**
 * The time things are read at when some modifiers of a stack change it ({@link ITimeModifier}), in the order of the stack: what comes after one
 * of them sees the time it gives, what comes before sees the real one, and two of them compose. It is asked with what is read
 * ({@link TimeTarget}) and, for a modifier or what a modifier reads, with the modifier itself, so only the ones before it count. Zero-UI.
 */
public final class ModifierTimeline
{
    /** A stack where nothing changes the time: every answer is the tick that was asked. */
    public static final ModifierTimeline NONE = new ModifierTimeline(List.of(), null, null, null);

    private final List<Modifier> order;
    /** The chain of body parts from the owner of each modifier to the form; {@code null} when all of them are the form's own. */
    private final List<String> prefixes;
    private final ModifierKeyframeContext context;
    private final ModifierKeyframeMaps maps;

    /** Whether some modifier of a stack changes the time at all, so a walk can skip the work (and the allocations) when none does. */
    public static boolean has(List<Modifier> stack)
    {
        if (stack != null)
        {
            for (Modifier modifier : stack)
            {
                if (modifier instanceof ITimeModifier)
                {
                    return true;
                }
            }
        }

        return false;
    }

    /** @param order the modifiers in the order they run */
    public static ModifierTimeline of(List<Modifier> order, ModifierKeyframeContext context, ModifierKeyframeMaps maps)
    {
        return has(order) ? new ModifierTimeline(order, null, context, maps) : NONE;
    }

    /**
     * The timeline of a form that hangs from no other, with the stack of its host (a film replay, an animation state) or {@code null} for none. A
     * form that may be a body part takes it from {@link ModifierStackWalk#timeline}, which counts the stacks above it.
     */
    public static ModifierTimeline of(ModifierStack form, ModifierStack host, ModifierKeyframeContext context, ModifierKeyframeMaps maps)
    {
        return has(form.getList()) || host != null && has(host.getList())
            ? new ModifierTimeline(ModifierEvaluationOrder.merge(form, host), null, context, maps)
            : NONE;
    }

    ModifierTimeline(List<Modifier> order, List<String> prefixes, ModifierKeyframeContext context, ModifierKeyframeMaps maps)
    {
        this.order = order;
        this.prefixes = prefixes;
        this.context = context;
        this.maps = maps;
    }

    /** Whether no modifier of the stack changes the time. */
    public boolean isEmpty()
    {
        return this.order.isEmpty();
    }

    /** The time a value is read at: every modifier of the stack counts. */
    public float timeOf(TimeTarget target, float tick)
    {
        return this.timeOf(target, tick, null);
    }

    /** The same, for something a modifier reads: only the ones before {@code until} count ({@code null}: all of them). */
    public float timeOf(TimeTarget target, float tick, Modifier until)
    {
        float time = tick;

        for (int i = this.next(target, time, 0, until); i >= 0; i = this.next(target, time, i + 1, until))
        {
            time = this.apply(i, time);
        }

        return time;
    }

    /** Whether some modifier changes the time of a target at a tick, even when the time it gives is the same. */
    public boolean covers(TimeTarget target, float tick)
    {
        return this.next(target, tick, 0, null) >= 0;
    }

    /**
     * The most the time of a target can be behind the real one. The copies of a Trail start from the time of the form, so what they read (the
     * history of the positions, the baked poses) has to reach back that far more than the longest lag; a history that is too short makes a
     * copy read nothing and be solved the ordinary way, which runs the animators with its own time.
     */
    public float lagOf(TimeTarget target, float tick, Modifier until)
    {
        float time = tick;
        float lag = 0F;

        for (int i = this.next(target, time, 0, until); i >= 0; i = this.next(target, time, i + 1, until))
        {
            lag += ((ITimeModifier) this.order.get(i)).timeLag(this.envOf(i, time));
            time = this.apply(i, time);
        }

        return lag;
    }

    /** Whether some modifier may cover one property, or one component, apart from the rest: only then its path has to be worked out. */
    public boolean coversSingleProperties()
    {
        for (Modifier modifier : this.order)
        {
            if (modifier instanceof ITimeModifier time && time.coversSingleProperties())
            {
                return true;
            }
        }

        return false;
    }

    /** The place of the next modifier that is on and changes the time of a target, from {@code from} on and before {@code until}; -1 for none. */
    private int next(TimeTarget target, float time, int from, Modifier until)
    {
        for (int i = from; i < this.order.size(); i++)
        {
            Modifier modifier = this.order.get(i);

            if (modifier == until)
            {
                return -1;
            }

            if (modifier instanceof ITimeModifier changer)
            {
                ModifierEnv env = this.envOf(i, time);

                if (ModifierGate.open(modifier, env) && changer.coversTime(this.prefixes == null ? target : target.from(this.prefixes.get(i)), env))
                {
                    return i;
                }
            }
        }

        return -1;
    }

    private float apply(int index, float time)
    {
        return ((ITimeModifier) this.order.get(index)).applyTime(time, this.envOf(index, time));
    }

    /** What a modifier that changes the time is evaluated with: its own keys are read at the time that reaches it, or at the one of a rule. */
    private ModifierEnv envOf(int index, float time)
    {
        float own = ModifierOwnTime.resolveHost(this.maps, this.order.get(index).instanceId.get(), time);

        return new ModifierEnv(own, this.context, this.maps, InstanceContext.ROOT);
    }
}
