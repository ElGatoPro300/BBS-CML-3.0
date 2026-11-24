package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.util.math.MatrixStack;

/**
 * What a structure draw needs to run the colour modifiers: the plan, the bounds of the structure measured in the stack
 * {@code root} (the structure's own space, from its corner), and the tint it is drawn with. A snapshot: the soft queue
 * replays it later.
 *
 * @param plan the effects to draw; empty when there are none (the structure is drawn as before)
 * @param root a copy of the stack of the structure, or {@code null} when the plan is empty
 */
public record StructureColor(ColorPassPlan plan, ColorBounds bounds, MatrixStack root, Color tint)
{
    /** Whether some effect has to be drawn, which makes the structure use the entity layers the model shader takes. */
    public boolean active()
    {
        return !this.plan.isEmpty();
    }
}
