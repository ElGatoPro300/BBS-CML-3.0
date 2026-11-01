package mchorse.bbs_mod.ui.utils.animation;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;

/** Scoped 2D entrance effect. Layout, input coordinates and 3D render state stay intact. */
public final class UIAppearance
{
    private boolean pending = true;
    private long started;

    public void restart()
    {
        this.pending = true;
        this.started = 0L;
    }

    public void render(IUIElement element, UIContext context)
    {
        float opacity = context.batcher.getOpacity();

        /* An ancestor owns the entrance for its entire subtree. Do not stack fades. */
        if (!UIAnimations.isEnabled() || opacity < 1F)
        {
            this.pending = false;
            this.started = 0L;
        }
        else if (this.pending)
        {
            this.pending = false;
            this.started = System.nanoTime();
        }

        float progress = this.started == 0L ? 1F
            : Math.min(1F, (System.nanoTime() - this.started) / (UIAnimations.DURATION * 1_000_000F));

        if (progress >= 1F)
        {
            this.started = 0L;
            element.render(context);
            return;
        }

        context.batcher.setOpacity(opacity * Easing.EASE_OUT_CUBIC.ease(progress));
        try
        {
            element.render(context);
        }
        finally
        {
            context.batcher.setOpacity(opacity);
        }
    }
}
