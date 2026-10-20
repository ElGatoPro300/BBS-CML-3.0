package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;

/**
 * Single entry point for a stack pass: one walk, bottom (index 0) to top, so
 * reordering the stack changes the result.
 */
public final class ModifierEvaluator
{
    public static void evaluate(ModifierStack stack, ModifierContext context)
    {
        for (Modifier modifier : stack.getAllTyped())
        {
            if (modifier.muted.get() || !modifier.enabled.get())
            {
                continue;
            }

            float envelope = modifier.envelope.get();

            if (envelope <= 0F)
            {
                continue;
            }

            context.setEnvelope(Math.min(envelope, 1F));
            modifier.evaluate(context);
        }

        context.setEnvelope(1F);
    }

    private ModifierEvaluator()
    {}
}
