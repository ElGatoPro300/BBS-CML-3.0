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
    private final UIAnimation visibility = new UIAnimation(UIAnimations.DURATION, Easing.EASE_OUT_CUBIC);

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

    public void render(UIContext context)
    {
        UIElement requested = this.element;
        if (requested != null && requested != this.displayed)
        {
            this.displayed = requested;
            this.visibility.set(0F);
        }

        this.visibility.setForward(requested != null);
        float factor = this.visibility.update();
        if (this.displayed == null || !this.displayed.canBeSeen() || this.visibility.isClosed())
        {
            this.displayed = null;
            return;
        }

        float opacity = context.batcher.getOpacity();
        context.batcher.setOpacity(opacity * factor);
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
}
