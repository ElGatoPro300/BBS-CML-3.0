package mchorse.bbs_mod.ui.framework.tooltips;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.animation.Easing;
import mchorse.bbs_mod.ui.utils.animation.UIAnimation;
import mchorse.bbs_mod.ui.utils.animation.UIAnimations;

public class UITooltip
{
    public UIElement element;
    public Area area = new Area();
    private UIElement displayed;
    private final UIAnimation entrance = new UIAnimation(UIAnimations.DURATION, Easing.EASE_OUT_CUBIC);
    /** Goes from 1 to 0, so easing in makes it fall from the first moment. */
    private final UIAnimation exit = new UIAnimation(UIAnimations.DURATION, Easing.EASE_IN_CUBIC);
    private boolean leaving;
    private float opacity;
    /** The opacity it had when the mouse left, as it can leave before the entrance ends. */
    private float leftOpacity;

    public void set(UIContext context, UIElement element)
    {
        this.element = element;

        if (element != null)
        {
            this.area.copy(element.area);
            this.area.x = context.globalX(this.area.x);
            this.area.y = context.globalY(this.area.y);
        }
    }

    public void render(ITooltip tooltip, UIContext context)
    {
        if (this.element == null || tooltip == null)
        {
            return;
        }

        tooltip.renderTooltip(context);
    }

    /** Fades the tooltip in, and out from where it was when the mouse leaves. */
    public void render(UIContext context)
    {
        UIElement requested = this.element;

        this.animate(requested);

        if (this.displayed == null || !this.displayed.canBeSeen() || this.leaving && this.exit.isClosed())
        {
            this.displayed = null;
            this.leaving = false;

            return;
        }

        float opacity = context.batcher.getOpacity();

        context.batcher.setOpacity(opacity * this.opacity);
        this.element = this.displayed;

        try
        {
            this.displayed.renderTooltip(context, this.area);
        }
        finally
        {
            this.element = requested;
            context.batcher.setOpacity(opacity);
        }
    }

    private void animate(UIElement requested)
    {
        if (requested != null)
        {
            if (requested != this.displayed)
            {
                this.displayed = requested;
                this.entrance.set(0F);
            }
            else if (this.leaving)
            {
                /* The mouse came back: the entrance goes on from the opacity that is left */
                this.entrance.set(1F - (float) Math.cbrt(1F - this.opacity));
            }

            this.leaving = false;
            this.entrance.forward();
            this.opacity = this.entrance.update();
        }
        else if (this.displayed != null)
        {
            if (!this.leaving)
            {
                this.leaving = true;
                this.leftOpacity = this.opacity;
                this.exit.set(1F);
                this.exit.backward();
            }

            this.opacity = this.leftOpacity * this.exit.update();
        }
    }
}
