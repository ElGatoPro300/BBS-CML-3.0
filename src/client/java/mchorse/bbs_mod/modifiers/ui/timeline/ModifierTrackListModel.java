package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;

/**
 * Mirrors a form {@link ModifierStack} as timeline track order (index 0 = applied
 * first). Does not own a parallel stack — reorder goes through the bound stack.
 */
public class ModifierTrackListModel
{
    private ModifierStack stack;

    public void bind(ModifierStack stack)
    {
        this.stack = stack;
    }

    public ModifierStack getStack()
    {
        return this.stack;
    }

    public boolean isEmpty()
    {
        return this.stack == null || this.stack.size() == 0;
    }

    /**
     * Order fingerprint for cheap change detection (instance ids in stack order).
     */
    public String orderFingerprint()
    {
        if (this.stack == null)
        {
            return "";
        }

        StringBuilder builder = new StringBuilder(this.stack.size() * 12);

        for (Modifier modifier : this.stack.getAllTyped())
        {
            builder.append(modifier.instanceId.get()).append('\n');
        }

        return builder.toString();
    }
}
