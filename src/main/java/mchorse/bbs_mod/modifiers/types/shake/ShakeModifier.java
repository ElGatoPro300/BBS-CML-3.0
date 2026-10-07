package mchorse.bbs_mod.modifiers.types.shake;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.runtime.ModifierContext;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/**
 * DATA reference modifier. Phase 1b only stubs amount/speed into the context
 * delta buffer; real oscillation math lands when a form/playback hook exists.
 */
public class ShakeModifier extends Modifier
{
    /** Stub channel until a shared transform layout is defined. */
    public static final int DELTA_AMOUNT = 0;
    public static final int DELTA_SPEED = 1;
    public static final int DELTA_COMPONENT_COUNT = 2;

    public final ValueFloat amount = new ValueFloat("amount", 0F);
    public final ValueFloat speed = new ValueFloat("speed", 1F);

    public ShakeModifier()
    {
        this.add(this.amount);
        this.add(this.speed);
    }

    @Override
    public Link getType()
    {
        return ShakeModifierType.ID;
    }

    @Override
    public void evaluate(ModifierContext context)
    {
        if (context.getComponentCount() < DELTA_COMPONENT_COUNT)
        {
            return;
        }

        context.addDelta(DELTA_AMOUNT, this.amount.get());
        context.addDelta(DELTA_SPEED, this.speed.get());
    }
}
