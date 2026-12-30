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
        BevelTable table = tableOf(form);

        return table == null ? null : table.plan(bones.get(), parent);
    }

    private static BevelTable tableOf(Form form)
    {
        if (reading || !RenderSystem.isOnRenderThread())
        {
            return null;
        }

        reading = true;

        try
        {
            return ModifierFrameTables.of(form).get(BevelTable.CAPABILITY);
        }
        finally
        {
            reading = false;
        }
    }

    /** Whether what hangs from a bone goes along with it (see {@link BevelTable#carries}). */
    public static boolean carries(Form form, String bone, Collection<String> bones, UnaryOperator<String> parent)
    {
        BevelTable table = tableOf(form);

        return table != null && table.carries(bone, bones, parent);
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
