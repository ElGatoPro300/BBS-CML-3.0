package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.overrides.ModifierOwnTime;
import mchorse.bbs_mod.modifiers.step.StepTimeline;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleHost;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The walk that capabilities which collect into a per-form table share (outlines, colours): the ancestors' stacks
 * (outermost first), the form's own, then the context stack, each top to bottom, like {@link ModifierPosePlayback}.
 * Each modifier that takes part is visited with its own tick. The Variables rules are prepared once before the walk.
 * Nothing is written onto the form.
 */
public final class ModifierStackWalk
{
    /** Receives a modifier that takes part, with the body-part prefix of its stack and the evaluation it runs in. */
    @FunctionalInterface
    public interface Visitor
    {
        void visit(Modifier modifier, String prefix, ModifierEnv env);
    }

    private ModifierStackWalk()
    {}

    /**
     * @param relevant which modifiers take part
     * @return whether any modifier that takes part reaches the form (nothing is visited, and no rule is prepared, otherwise)
     */
    public static boolean walk(
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers,
        Predicate<Modifier> relevant,
        Visitor visitor
    )
    {
        if (!ModifiersFeatures.isEnabled() || form == null || context == null)
        {
            return false;
        }

        ModifierHostChain chain = form.modifierPlayback.hostChain(form);
        Form owner = chain.depth() == 0 ? form : chain.ancestor(0);
        ModifierEvaluationOrder.Split split = ModifierEvaluationOrder.split(
            owner.modifiers.getAllTyped(), contextModifiers == null ? null : contextModifiers.getAllTyped()
        );

        if (!any(form, chain, split, relevant))
        {
            return false;
        }

        Map<Modifier, Float> ticks = form.modifierPlayback.getModifierTicks();
        InstanceContext instance = form.modifierPlayback.getInstance();
        List<Modifier> order = stepOrder(form, chain, split);

        ModifierRuleHost.prepareForInstance(
            maps, context, tick, ModifierEvaluationOrder.merge(owner.modifiers, contextModifiers), instance
        );

        for (int i = 0; i < chain.depth(); i++)
        {
            walkStack(i == 0 ? split.head() : chain.ancestor(i).modifiers.getAllTyped(), chain.prefixFrom(i), crossesFramebuffer(chain, i), relevant, visitor, context, maps, tick, ticks, order, instance);
        }

        walkStack(chain.depth() > 0 ? form.modifiers.getAllTyped() : split.head(), "", false, relevant, visitor, context, maps, tick, ticks, order, instance);
        walkStack(split.tail(), chain.prefixFrom(0), crossesFramebuffer(chain, 0), relevant, visitor, context, maps, tick, ticks, order, instance);

        return true;
    }

    /**
     * The modifiers of every stack the walk visits, in the order it visits them, when a Step is among them; {@code null}
     * otherwise (the common case: nothing is allocated and nothing is asked of the Step).
     */
    static List<Modifier> stepOrder(Form form, ModifierHostChain chain, ModifierEvaluationOrder.Split split)
    {
        boolean steps = StepTimeline.hasStep(split.head()) || StepTimeline.hasStep(split.tail()) || StepTimeline.hasStep(form.modifiers.getAllTyped());

        for (int i = 1; i < chain.depth() && !steps; i++)
        {
            steps = StepTimeline.hasStep(chain.ancestor(i).modifiers.getAllTyped());
        }

        if (!steps)
        {
            return null;
        }

        List<Modifier> order = new ArrayList<>();

        for (int i = 0; i < chain.depth(); i++)
        {
            order.addAll(i == 0 ? split.head() : chain.ancestor(i).modifiers.getAllTyped());
        }

        order.addAll(chain.depth() > 0 ? form.modifiers.getAllTyped() : split.head());
        order.addAll(split.tail());

        return order;
    }

    private static boolean any(Form form, ModifierHostChain chain, ModifierEvaluationOrder.Split split, Predicate<Modifier> relevant)
    {
        if (any(split.head(), relevant) || any(split.tail(), relevant) || any(form.modifiers.getAllTyped(), relevant))
        {
            return true;
        }

        for (int i = 1; i < chain.depth(); i++)
        {
            if (any(chain.ancestor(i).modifiers.getAllTyped(), relevant))
            {
                return true;
            }
        }

        return false;
    }

    private static boolean any(List<Modifier> stack, Predicate<Modifier> relevant)
    {
        for (Modifier modifier : stack)
        {
            if (relevant.test(modifier))
            {
                return true;
            }
        }

        return false;
    }

    /** @return whether a framebuffer form is among the ancestors from this one down to the host: what lies below it is drawn into its own target */
    private static boolean crossesFramebuffer(ModifierHostChain chain, int from)
    {
        for (int i = from; i < chain.depth(); i++)
        {
            if (chain.ancestor(i) instanceof FramebufferForm)
            {
                return true;
            }
        }

        return false;
    }

    private static void walkStack(
        List<Modifier> stack,
        String prefix,
        boolean framebufferBoundary,
        Predicate<Modifier> relevant,
        Visitor visitor,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float baseTick,
        Map<Modifier, Float> ticks,
        List<Modifier> order,
        InstanceContext instance
    )
    {
        for (Modifier modifier : stack)
        {
            if (!relevant.test(modifier))
            {
                continue;
            }

            float tick = ticks == null ? baseTick : ticks.getOrDefault(modifier, baseTick);

            /* A rule on the time of the modifier replaces or shifts the tick it reads its own keys at, before the Step snaps it */
            tick = ModifierOwnTime.resolveHost(maps, modifier.instanceId.get(), tick);

            /* The modifiers after a Step read the stepped time of the form */
            if (order != null)
            {
                tick = StepTimeline.formTime(order, modifier, context, maps, tick);
            }

            visitor.visit(modifier, prefix, new ModifierEnv(tick, context, maps, instance, framebufferBoundary));
        }
    }
}
