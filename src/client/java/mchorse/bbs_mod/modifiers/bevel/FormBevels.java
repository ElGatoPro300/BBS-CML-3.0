package mchorse.bbs_mod.modifiers.bevel;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierFrameTables;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/** Reads how much the edges of a form are rounded in the frame that is being drawn. */
public final class FormBevels
{
    /** Whether it is being read: what a modifier asks of the model meanwhile is answered with the one that has its edges sharp. */
    private static boolean reading;

    private FormBevels()
    {}

    /** @return {@code null} for nothing, and out of the drawing, where nobody sees the edges */
    public static BevelPlan of(Form form, Supplier<? extends Collection<String>> bones, UnaryOperator<String> parent)
    {
        if (reading || !RenderSystem.isOnRenderThread())
        {
            return null;
        }

        reading = true;

        try
        {
            BevelTable table = ModifierFrameTables.of(form).get(BevelTable.CAPABILITY);

            return table == null ? null : table.plan(bones.get(), parent);
        }
        finally
        {
            reading = false;
        }
    }

    /**
     * The one of a form without bones.
     *
     * @param root where the form is drawn
     */
    public static EdgeAmount whole(Form form, Matrix4f root)
    {
        BevelPlan plan = of(form, List::of, (bone) -> null);

        return plan == null ? null : EdgeAmount.of(plan.whole(), plan.segments(), root);
    }
}
