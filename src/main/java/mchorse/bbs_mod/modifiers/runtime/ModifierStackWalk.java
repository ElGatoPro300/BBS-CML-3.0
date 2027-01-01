package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleHost;

import java.util.List;
import java.util.function.Predicate;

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
        if (!ModifiersFeatures.isAnyEnabled() || form == null || context == null)
        {
            return false;
        }

        ModifierHostStacks stacks = ModifierHostStacks.of(form, contextModifiers);

        if (!stacks.contain(enabled(relevant)))
        {
            return false;
        }

        visit(form, stacks, context, maps, tick, contextModifiers, relevant, visitor);

        return true;
    }

    /** Leaves out the family that is turned off; with both on nothing is looked up. */
    private static Predicate<Modifier> enabled(Predicate<Modifier> relevant)
    {
        if (ModifiersFeatures.isEnabled() && ModifiersFeatures.areConstraintsEnabled())
        {
            return relevant;
        }

        return (modifier) -> relevant.test(modifier) && ModifiersFeatures.isEnabled(ModifierFamily.of(modifier));
    }

    /** What changes the time of a form at any depth of the tree, and of its modifiers, for what reads the form without walking its stacks. */
    public static ModifierTimeline timeline(Form form, ModifierStack contextModifiers, ModifierKeyframeContext context, ModifierKeyframeMaps maps)
    {
        return ModifierHostStacks.of(form, contextModifiers).timeline(context, maps);
    }

    /** Leaves the rules ready as they are for a form that is armed, for what reads its modifiers and may come before its walks. */
    public static void prepare(Form form)
    {
        ModifierPlaybackFrame frame = form.modifierPlayback;

        if (frame.isExplicit() && frame.getMaps() != null)
        {
            ModifierHostStacks stacks = ModifierHostStacks.of(form, frame.getContextModifiers());

            ModifierRuleHost.prepareForFrame(frame, frame.getMaps(), frame.getContext(), frame.getTick(), stacks.owner().modifiers, frame.getContextModifiers(), stacks.ruled());
        }
    }

    /** The walk itself. It prepares the rules even when no modifier takes part: the pose walk leaves them ready for what reads them after it. */
    static void visit(
        Form form,
        ModifierHostStacks stacks,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers,
        Predicate<Modifier> relevant,
        Visitor visitor
    )
    {
        ModifierEnv env = new ModifierEnv(tick, context, maps, form.modifierPlayback.getInstance());
        ModifierClock clock = new ModifierClock(env, form.modifierPlayback.getModifierTicks(), stacks.timeline(context, maps), TimeTarget.MODIFIER);

        Predicate<Modifier> running = enabled(relevant);

        ModifierRuleHost.prepareForFrame(form.modifierPlayback, maps, context, tick, stacks.owner().modifiers, contextModifiers, stacks.ruled());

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
                if (!running.test(modifier))
                {
                    continue;
                }

                ModifierEnv own = clock.envOf(modifier, stackEnv).withFade(form.modifierPlayback.fadeOf(modifier));

                if (ModifierGate.open(modifier, own))
                {
                    visitor.visit(modifier, place, own);
                }
            }
        }
    }
}
