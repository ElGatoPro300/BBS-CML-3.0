package mchorse.bbs_mod.modifiers.instances;

import mchorse.bbs_mod.modifiers.model.Modifier;

import java.util.List;

/**
 * Walks modifiers in evaluation order and expands them at generators. Modifiers
 * before a generator are visited once; the modifiers after it are visited once
 * per instance, with that instance's context, in instance order. Generators
 * nest: for each instance of an outer generator the rest of the walk expands
 * again at the next generator, so contexts compose. Zero-UI.
 */
public final class InstanceWalk
{
    /** Evaluation-time decisions that depend on keys and the rest of the host. */
    public interface Host
    {
        /** Whether the modifier takes part (enabled, resolved at the current tick). */
        default boolean isActive(Modifier modifier)
        {
            return true;
        }

        /** Instances of a generator at the current tick (keyed counts), the original included. */
        default int instanceCount(IInstanceGenerator generator, Modifier modifier)
        {
            return generator.getInstanceCount();
        }

        /** Lets the host adjust an instance after the generator filled its defaults. */
        default void configure(IInstanceGenerator generator, Modifier modifier, InstanceContext.Builder instance)
        {
        }
    }

    public interface Visitor
    {
        /**
         * @param context context of the generators above {@code modifier}
         *                ({@link InstanceContext#ROOT} before any generator;
         *                a generator itself is visited with its parent context)
         */
        void visit(Modifier modifier, InstanceContext context);
    }

    private static final Host DEFAULT_HOST = new Host()
    {
    };

    private InstanceWalk()
    {
    }

    public static void walk(List<Modifier> ordered, Visitor visitor)
    {
        walk(ordered, DEFAULT_HOST, visitor);
    }

    public static void walk(List<Modifier> ordered, Host host, Visitor visitor)
    {
        if (ordered == null || visitor == null)
        {
            return;
        }

        run(ordered, 0, InstanceContext.ROOT, host == null ? DEFAULT_HOST : host, visitor);
    }

    /**
     * Number of instances of the whole walk (product over nested generators),
     * for diagnostics and cost estimates.
     */
    public static long countInstances(List<Modifier> ordered, Host host)
    {
        return ordered == null ? 1L : count(ordered, 0, host == null ? DEFAULT_HOST : host);
    }

    private static void run(List<Modifier> ordered, int from, InstanceContext context, Host host, Visitor visitor)
    {
        for (int i = from; i < ordered.size(); i++)
        {
            Modifier modifier = ordered.get(i);

            if (modifier == null || !host.isActive(modifier))
            {
                continue;
            }

            visitor.visit(modifier, context);

            if (!(modifier instanceof IInstanceGenerator generator))
            {
                continue;
            }

            int count = Math.max(1, host.instanceCount(generator, modifier));

            for (int index = 0; index < count; index++)
            {
                InstanceContext.Builder builder = InstanceContext.builder(context, index, count);

                generator.configureInstance(builder);
                host.configure(generator, modifier, builder);
                run(ordered, i + 1, builder.build(), host, visitor);
            }

            return;
        }
    }

    private static long count(List<Modifier> ordered, int from, Host host)
    {
        for (int i = from; i < ordered.size(); i++)
        {
            Modifier modifier = ordered.get(i);

            if (modifier == null || !host.isActive(modifier) || !(modifier instanceof IInstanceGenerator generator))
            {
                continue;
            }

            return Math.max(1, host.instanceCount(generator, modifier)) * count(ordered, i + 1, host);
        }

        return 1L;
    }
}
