package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.ui.framework.UIContext;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.function.BooleanSupplier;

/** What surrounds the drawing of a form in the interface: its light, its depth and the state that is put back after it. */
public final class FormStage
{
    private FormStage()
    {}

    /** @param deep whether the form is drawn with depth, and not with the pieces of the interface */
    public static void draw(UIContext context, int x1, int y1, int x2, int y2, boolean deep, Runnable form)
    {
        GuiDraws.separate(context.batcher);

        Vector3f lightA = new Vector3f(0F, 1F, -0.2F).normalize();
        Vector3f lightB = new Vector3f(-0.85F, 0.85F, 1F).normalize();

        WorldLights.level(lightA, lightB, new Matrix4f());

        try
        {
            form.run();
        }
        finally
        {
            GuiDraws.restoreState();
        }

        GuiDraws.separate(context.batcher);
    }

    /** Draws a form out of the interface, over what the game shows. */
    public static void overHud(UIContext context, Runnable form)
    {
        form.run();
    }

    /** Draws the arm of a preview. */
    public static boolean arm(FormRenderingContext context, BooleanSupplier arm)
    {
        return arm.getAsBoolean();
    }
}
