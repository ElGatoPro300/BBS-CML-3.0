package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleHost;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * The walk over the stacks that reach a form ({@link ModifierHostStacks}): the ancestors' (outermost first), the form's own, then the context
 * stack, each top to bottom. Every modifier that takes part and is on ({@link ModifierGate}) is visited with its own time ({@link ModifierClock}).
 * The pose, and the capabilities that collect into a table of the form (outlines, colours), are visitors of it. The Variables rules are prepared
 * once before the walk (and reused by the other walks of the same arming in the same frame, see {@link ModifierRuleHost#prepareForFrame}).
 * Nothing is written onto the form.
 */
public final class ModifierStackWalk
{
    /** Receives a modifier that takes part, with where the form is from its stack and the evaluation it runs in. */
    @FunctionalInterface
    public interface Visitor
    {
        void visit(Modifier modifier, ModifierStackPlace place, ModifierEnv env);
    }

    private ModifierStackWalk()
    {}

    /**
     * @param relevant which modifiers take part
     * @return whether some modifier that takes part reaches the form, on or off (nothing is visited, and no rule is prepared, otherwise)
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

        ModifierHostStacks stacks = ModifierHostStacks.of(form, contextModifiers);
        int mask = stacks.mask(bits);

        if (mask != 0)
        {
            visit(form, stacks, context, maps, tick, contextModifiers, bits, visitor);
        }

        return mask;
    }

    /** What changes the time of a form at any depth of the tree, and of its modifiers, for what reads the form without walking its stacks. */
    public static ModifierTimeline timeline(Form form, ModifierStack contextModifiers, ModifierKeyframeContext context, ModifierKeyframeMaps maps)
    {
        return ModifierHostStacks.of(form, contextModifiers).timeline(context, maps);
    }

    /** The walk itself. It prepares the rules even when no modifier takes part: the pose walk leaves them ready for what reads them after it. */
    static void visit(
        Form form,
        ModifierHostStacks stacks,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers,
        ToIntFunction<Modifier> bits,
        Visitor visitor
    )
    {
        ModifierEnv env = new ModifierEnv(tick, context, maps, form.modifierPlayback.getInstance());
        ModifierClock clock = new ModifierClock(env, form.modifierPlayback.getModifierTicks(), stacks.timeline(context, maps), TimeTarget.MODIFIER);

        ModifierRuleHost.prepareForFrame(form.modifierPlayback, maps, context, tick, stacks.owner().modifiers, contextModifiers);

        for (int i = 0; i < stacks.size(); i++)
        {
            List<Modifier> stack = stacks.get(i);

            if (stack.isEmpty())
            {
                continue;
            }

            ModifierStackPlace place = stacks.place(i);
            ModifierEnv stackEnv = place.framebufferBoundary() ? env.withFramebufferBoundary(true) : env;

            for (Modifier modifier : stack)
            {
                if (bits.applyAsInt(modifier) == 0)
                {
                    continue;
                }

                ModifierEnv own = clock.envOf(modifier, stackEnv);

                if (ModifierGate.open(modifier, own))
                {
                    visitor.visit(modifier, place, own);
                }
            }
        }
    }
}
