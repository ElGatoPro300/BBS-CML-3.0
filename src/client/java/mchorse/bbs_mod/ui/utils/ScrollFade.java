package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.animation.UIAnimations;

/**
 * The dark fade along the edges of a scrolling surface, saying there is more content
 * past the edge rather than the list simply being cut off.
 *
 * <p>Each edge eases in and out instead of snapping, so reaching the end of a list
 * does not blink the fade away. One of these belongs to one surface: the eased value
 * is the only state it keeps, and it is driven off the wall clock so the ease takes
 * the same time however fast the game is drawing.</p>
 */
public class ScrollFade
{
    private static final int SIZE = 14;
    /** Darkness at the very edge, easing to nothing over {@link #SIZE}. */
    private static final int ALPHA = 0xbf;
    private static final float FADE_MS = 160F;
    /**
     * Smooth scrolling eases towards its target and never quite lands on it, so both
     * ends need a pixel of slack or a fully scrolled surface keeps its fade.
     */
    private static final double EPSILON = 1D;

    private float top;
    private float bottom;
    private long lastTime;

    public void render(UIContext context, Area area, Scroll scroll)
    {
        int size = Math.min(SIZE, area.h / 3);
        long now = System.currentTimeMillis();
        /* First frame has no elapsed time to go on, so it just picks up the targets */
        float step = this.lastTime == 0L || !UIAnimations.isEnabled() ? 1F : (now - this.lastTime) / FADE_MS;
        boolean scrollable = size > 0 && scroll.hasScrollbar();
        double at = scroll.getScroll();

        this.lastTime = now;
        this.top = ease(this.top, scrollable && at > EPSILON ? 1F : 0F, step);
        this.bottom = ease(this.bottom, scrollable && at < scroll.scrollSize - area.h - EPSILON ? 1F : 0F, step);

        if (this.top > 0F)
        {
            context.batcher.gradientVBox(area.x, area.y, area.ex(), area.y + size, alpha(this.top), 0);
        }

        if (this.bottom > 0F)
        {
            context.batcher.gradientVBox(area.x, area.ey() - size, area.ex(), area.ey(), 0, alpha(this.bottom));
        }
    }

    private static float ease(float value, float target, float step)
    {
        return value < target ? Math.min(target, value + step) : Math.max(target, value - step);
    }

    private static int alpha(float factor)
    {
        return (int) (ALPHA * factor) << 24;
    }
}
