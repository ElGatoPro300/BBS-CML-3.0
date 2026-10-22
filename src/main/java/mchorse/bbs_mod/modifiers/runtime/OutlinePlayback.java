package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.effects.IOutlineModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.OutlineTarget;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.outline.OutlineTable;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleHost;

import java.util.List;
import java.util.Map;

/**
 * Collects the Outline modifiers that reach a form into its {@link OutlineTable}. It walks the same stacks, in the same
 * order, as {@link ModifierPosePlayback}: the ancestors' stacks (outermost first), the form's own, then the context
 * stack, each top to bottom; each modifier is evaluated at its own tick. Nothing is written onto the form.
 */
public final class OutlinePlayback
{
    private OutlinePlayback()
    {}

    /**
     * @return the table of the form for this frame, or {@code null} when no modifier outlines anything
     */
    public static OutlineTable collect(
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers
    )
    {
        if (!ModifiersFeatures.isEnabled() || form == null || context == null)
        {
            return null;
        }

        ModifierHostChain chain = form.modifierPlayback.hostChain(form);
        Form owner = chain.depth() == 0 ? form : chain.ancestor(0);
        ModifierEvaluationOrder.Split split = ModifierEvaluationOrder.split(
            owner.modifiers.getAllTyped(), contextModifiers == null ? null : contextModifiers.getAllTyped()
        );

        if (!hasOutline(form, chain, split))
        {
            return null;
        }

        Map<Modifier, Float> ticks = form.modifierPlayback.getModifierTicks();
        OutlineTable table = new OutlineTable();

        ModifierRuleHost.prepareForInstance(
            maps, context, tick, ModifierEvaluationOrder.merge(owner.modifiers, contextModifiers), form.modifierPlayback.getInstance()
        );

        for (int i = 0; i < chain.depth(); i++)
        {
            walk(form, table, i == 0 ? split.head() : chain.ancestor(i).modifiers.getAllTyped(), chain.prefixFrom(i), context, maps, tick, ticks);
        }

        walk(form, table, chain.depth() > 0 ? form.modifiers.getAllTyped() : split.head(), "", context, maps, tick, ticks);
        walk(form, table, split.tail(), chain.prefixFrom(0), context, maps, tick, ticks);

        return table.isEmpty() ? null : table;
    }

    private static boolean hasOutline(Form form, ModifierHostChain chain, ModifierEvaluationOrder.Split split)
    {
        if (anyOutline(split.head()) || anyOutline(split.tail()) || anyOutline(form.modifiers.getAllTyped()))
        {
            return true;
        }

        for (int i = 1; i < chain.depth(); i++)
        {
            if (anyOutline(chain.ancestor(i).modifiers.getAllTyped()))
            {
                return true;
            }
        }

        return false;
    }

    private static boolean anyOutline(List<Modifier> stack)
    {
        for (Modifier modifier : stack)
        {
            if (modifier instanceof IOutlineModifier)
            {
                return true;
            }
        }

        return false;
    }

    private static void walk(
        Form form,
        OutlineTable table,
        List<Modifier> stack,
        String prefix,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float baseTick,
        Map<Modifier, Float> ticks
    )
    {
        OutlineTarget target = new OutlineTarget(form, table, prefix);
        InstanceContext instance = form.modifierPlayback.getInstance();

        for (Modifier modifier : stack)
        {
            if (!(modifier instanceof IOutlineModifier effect))
            {
                continue;
            }

            float tick = ticks == null ? baseTick : ticks.getOrDefault(modifier, baseTick);

            effect.contributeOutline(target, new ModifierEnv(tick, context, maps, instance));
        }
    }
}
