package mchorse.bbs_mod.ui.film.toolbar.modes;

import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickVisuals;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;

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

    /** Whether the active mode is asking for a track and this one would do. */
    public boolean highlights(UIKeyframeSheet sheet)
    {
        return this.active instanceof TrackPickInteraction pick && pick.isEligible(sheet);
    }

    public boolean isActive()
    {
        return this.active != null;
    }

    /** Whether this very mode is the one on. */
    public boolean isActive(TimelineInteraction mode)
    {
        return mode != null && this.active == mode;
    }

    /** A click on the part of the timeline the mode points at. True when the mode takes it. */
    public boolean click(UIContext context)
    {
        if (this.active == null || context.mouseButton > 1)
        {
            return false;
        }

        TimelineInteraction clicked = this.active;

        /* What the mode does may start another one, which has to stay */
        if (context.mouseButton == 1 || (clicked.confirm(context) && this.active == clicked))
        {
            this.cancel();
        }

        return true;
    }

    public boolean keyPressed(UIContext context)
    {
        if (this.active != null && !context.isPressed(InputCodes.KEY_ESCAPE) && this.active.keyPressed(context))
        {
            return true;
        }

        if (this.active == null || !context.isPressed(InputCodes.KEY_ESCAPE))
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
