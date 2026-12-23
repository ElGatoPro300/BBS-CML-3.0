package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleHost;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * The walk that capabilities which collect into a per-form table share (outlines, colours): the ancestors' stacks
 * (outermost first), the form's own, then the context stack, each top to bottom, like {@link ModifierPosePlayback}.
 * Each modifier that takes part is visited with its own tick. The Variables rules are prepared once before the walk (and reused by
 * the other walks of the same arming in the same frame, see {@link ModifierRuleHost#prepareForFrame}). Nothing is written onto the form.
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
        return walkMask(form, context, maps, tick, contextModifiers, (modifier) -> relevant.test(modifier) ? 1 : 0, visitor) != 0;
    }

    /**
     * The same walk for several capabilities at once: a modifier takes part when it has any of the bits, and each bit tells a
     * capability it implements.
     *
     * @param bits the capabilities of a modifier (0: it does not take part)
     * @return the bits of every modifier that reaches the form, together (0: nothing is visited, and no rule is prepared)
     */
    public static int walkMask(
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers,
        ToIntFunction<Modifier> bits,
        Visitor visitor
    )
    {
        if (!ModifiersFeatures.isEnabled() || form == null || context == null)
        {
            return 0;
        }

        ModifierHostChain chain = form.modifierPlayback.hostChain(form);
        Form owner = chain.depth() == 0 ? form : chain.ancestor(0);
        ModifierEvaluationOrder.Split split = ModifierEvaluationOrder.split(
            owner.modifiers.getAllTyped(), contextModifiers == null ? null : contextModifiers.getAllTyped()
        );

        int mask = mask(form, chain, split, bits);

        if (mask == 0)
        {
            return 0;
        }

        ModifierEnv env = new ModifierEnv(tick, context, maps, form.modifierPlayback.getInstance());
        ModifierClock clock = new ModifierClock(env, form.modifierPlayback.getModifierTicks(), timeOrder(form, chain, split), TimeTarget.MODIFIER);

        ModifierRuleHost.prepareForFrame(form.modifierPlayback, maps, context, tick, owner.modifiers, contextModifiers);

        for (int i = 0; i < chain.depth(); i++)
        {
            walkStack(i == 0 ? split.head() : chain.ancestor(i).modifiers.getAllTyped(), chain.prefixFrom(i), crossesFramebuffer(chain, i), bits, visitor, clock, env);
        }

        walkStack(chain.depth() > 0 ? form.modifiers.getAllTyped() : split.head(), "", false, bits, visitor, clock, env);
        walkStack(split.tail(), chain.prefixFrom(0), crossesFramebuffer(chain, 0), bits, visitor, clock, env);

        return mask;
    }

    /** {@link #timeOrder(Form, ModifierHostChain, ModifierEvaluationOrder.Split)} for what reads a form without walking its stacks. */
    public static List<Modifier> timeOrder(Form form, ModifierStack contextModifiers)
    {
        ModifierHostChain chain = form.modifierPlayback.hostChain(form);
        Form owner = chain.depth() == 0 ? form : chain.ancestor(0);

        return timeOrder(form, chain, ModifierEvaluationOrder.split(
            owner.modifiers.getAllTyped(), contextModifiers == null ? null : contextModifiers.getAllTyped()
        ));
    }

    /**
     * The modifiers of every stack the walk visits, in the order it visits them, when one that changes the time is
     * among them; {@code null} otherwise (the common case: nothing is allocated).
     */
    static List<Modifier> timeOrder(Form form, ModifierHostChain chain, ModifierEvaluationOrder.Split split)
    {
        boolean changes = ModifierTimeline.has(split.head()) || ModifierTimeline.has(split.tail()) || ModifierTimeline.has(form.modifiers.getAllTyped());

        for (int i = 1; i < chain.depth() && !changes; i++)
        {
            changes = ModifierTimeline.has(chain.ancestor(i).modifiers.getAllTyped());
        }

        if (!changes)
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

    /** @return the bits of every modifier of the stacks the walk visits, together */
    private static int mask(Form form, ModifierHostChain chain, ModifierEvaluationOrder.Split split, ToIntFunction<Modifier> bits)
    {
        int mask = mask(split.head(), bits) | mask(split.tail(), bits) | mask(form.modifiers.getAllTyped(), bits);

        for (int i = 1; i < chain.depth(); i++)
        {
            mask |= mask(chain.ancestor(i).modifiers.getAllTyped(), bits);
        }

        return mask;
    }

    private static int mask(List<Modifier> stack, ToIntFunction<Modifier> bits)
    {
        int mask = 0;

        for (Modifier modifier : stack)
        {
            mask |= bits.applyAsInt(modifier);
        }

        return mask;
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
        ToIntFunction<Modifier> bits,
        Visitor visitor,
        ModifierClock clock,
        ModifierEnv env
    )
    {
        ModifierEnv stackEnv = framebufferBoundary ? env.withFramebufferBoundary(true) : env;

        for (Modifier modifier : stack)
        {
            if (bits.applyAsInt(modifier) == 0)
            {
                continue;
            }

            visitor.visit(modifier, prefix, clock.envOf(modifier, stackEnv));
        }
    }
}
