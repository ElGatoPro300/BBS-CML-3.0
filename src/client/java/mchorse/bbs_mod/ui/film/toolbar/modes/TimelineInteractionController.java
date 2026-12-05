package mchorse.bbs_mod.ui.film.toolbar.modes;

import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickVisuals;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;

import org.lwjgl.glfw.GLFW;

/** Holds the mode a timeline is in, at most one, and routes to it the input and the drawing of that timeline. */
public class TimelineInteractionController
{
    private TimelineInteraction active;

    public void enter(TimelineInteraction interaction)
    {
        this.active = interaction;
    }

    public void cancel()
    {
        this.active = null;
    }

    public boolean isActive()
    {
        return this.active != null;
    }

    /** A click on the part of the timeline the mode points at. True when the mode takes it. */
    public boolean click(UIContext context)
    {
        if (this.active == null || context.mouseButton > 1)
        {
            return false;
        }

        if (context.mouseButton == 1 || this.active.confirm(context))
        {
            this.cancel();
        }

        return true;
    }

    public boolean keyPressed(UIContext context)
    {
        if (this.active == null || !context.isPressed(GLFW.GLFW_KEY_ESCAPE))
        {
            return false;
        }

        this.cancel();

        return true;
    }

    public void renderPreview(UIContext context)
    {
        if (this.active != null)
        {
            this.active.renderPreview(context);
        }
    }

    public void renderHint(UIContext context, Area bounds)
    {
        if (this.active != null)
        {
            ModifierTrackPickVisuals.renderHint(context, bounds, this.active.getHint());
        }
    }
}
