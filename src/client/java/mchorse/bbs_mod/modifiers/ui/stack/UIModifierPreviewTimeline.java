package mchorse.bbs_mod.modifiers.ui.stack;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.modifiers.runtime.ModifierPreviewClock;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Scrub bar over the preview window. Clicking or dragging pauses the clock and
 * moves the playhead; the playhead stops at the window end while the real tick
 * keeps counting.
 */
public class UIModifierPreviewTimeline extends UIElement
{
    private static final int BAR_HEIGHT = 12;
    private static final int PLAYHEAD_HALF_WIDTH = 1;

    private ModifierPreviewClock clock;
    private boolean scrubbing;

    public void setClock(ModifierPreviewClock clock)
    {
        this.clock = clock;
        this.scrubbing = false;
    }

    @Override
    public void render(UIContext context)
    {
        if (this.clock != null)
        {
            if (this.scrubbing)
            {
                this.seek(context);
            }

            float progress = this.clock.visibleTime() / this.clock.getWindow();
            int playhead = this.area.x + (int) (this.area.w * progress);
            int barTop = this.area.y + (this.area.h - BAR_HEIGHT) / 2;
            int barBottom = barTop + BAR_HEIGHT;

            context.batcher.box(this.area.x, barTop, this.area.ex(), barBottom, Colors.A50 | BBSSettings.primaryColor.get());
            context.batcher.box(this.area.x, barTop, playhead, barBottom, Colors.A100 | BBSSettings.primaryColor.get());
            context.batcher.box(playhead - PLAYHEAD_HALF_WIDTH, barTop, playhead + PLAYHEAD_HALF_WIDTH, barBottom, Colors.WHITE);
        }

        super.render(context);
    }

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (this.clock == null || context.mouseButton != 0 || !this.area.isInside(context))
        {
            return false;
        }

        this.scrubbing = true;
        this.clock.pause();
        this.seek(context);

        return true;
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        if (this.scrubbing)
        {
            this.scrubbing = false;

            return true;
        }

        return super.subMouseReleased(context);
    }

    private void seek(UIContext context)
    {
        float fraction = MathUtils.clamp((context.mouseX - this.area.x) / (float) this.area.w, 0F, 1F);

        this.clock.setTime(fraction * this.clock.getWindow());
    }
}
