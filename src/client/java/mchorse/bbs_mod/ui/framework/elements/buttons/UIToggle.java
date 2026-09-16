package mchorse.bbs_mod.ui.framework.elements.buttons;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.ITextColoring;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.interps.Lerps;

import java.util.function.Consumer;

public class UIToggle extends UIClickable<UIToggle> implements ITextColoring
{
    private static final int TRACK_W = 20;
    private static final int TRACK_H = 12;
    private static final int TRACK_GAP = 2;
    private static final int KNOB_W = 8;
    private static final int KNOB_INSET = 2;
    private static final int SHADOW_OFFSET = 1;
    private static final long SLIDE_MS = 120L;

    public IKey label;
    public int color = Colors.WHITE;
    public boolean textShadow = true;
    private boolean value;

    /* Knob slide. One long and one boolean; once the slide is over the clock is not
     * read again until the next flip. */
    private boolean slideFrom;
    private long slideAt;

    public UIToggle(IKey label, Consumer<UIToggle> callback)
    {
        this(label, false, callback);
    }

    public UIToggle(IKey label, boolean value, Consumer<UIToggle> callback)
    {
        super(callback);

        this.label = label;
        this.value = value;
        this.h(14);
    }

    @Override
    public void setColor(int color, boolean shadow)
    {
        this.color(color, shadow);
    }

    public UIToggle label(IKey label)
    {
        this.label = label;

        return this;
    }

    public UIToggle setValue(boolean value)
    {
        this.slide(value);

        this.value = value;

        return this;
    }

    /** Remember where the knob was, so it can travel from there to its new side. */
    private void slide(boolean to)
    {
        if (to != this.value)
        {
            this.slideFrom = this.value;
            this.slideAt = System.currentTimeMillis();
        }
    }

    /** 0 while the knob is still at its old side, 1 once it has arrived. */
    private float getSlide()
    {
        if (this.slideAt == 0L)
        {
            return 1F;
        }

        float t = (System.currentTimeMillis() - this.slideAt) / (float) SLIDE_MS;

        if (t >= 1F)
        {
            this.slideAt = 0L;

            return 1F;
        }

        /* Ease out cubic, so it settles rather than stopping dead */
        return 1F - (1F - t) * (1F - t) * (1F - t);
    }

    public UIToggle color(int color)
    {
        return this.color(color, true);
    }

    public UIToggle color(int color, boolean textShadow)
    {
        this.color = color;
        this.textShadow = textShadow;

        return this;
    }

    public boolean getValue()
    {
        return this.value;
    }

    @Override
    protected void click(int mouseWheel)
    {
        this.slide(!this.value);

        this.value = !this.value;

        super.click(mouseWheel);
    }

    @Override
    protected UIToggle get()
    {
        return this;
    }

    /** Straight per channel blend of two RGB colours; alpha is added by the caller. */
    private static int blend(int from, int to, float factor)
    {
        int r = Math.round(Lerps.lerp((from >> 16) & 0xff, (to >> 16) & 0xff, factor));
        int g = Math.round(Lerps.lerp((from >> 8) & 0xff, (to >> 8) & 0xff, factor));
        int b = Math.round(Lerps.lerp(from & 0xff, to & 0xff, factor));

        return (r << 16) | (g << 8) | b;
    }

    /**
     * Fill a box over its own shadow. The shadow falls down and to the right rather than
     * ringing the whole box, which at this size just reads as a black outline.
     */
    private void renderShadowed(UIContext context, int x1, int y1, int x2, int y2, int color)
    {
        context.batcher.box(x1 + SHADOW_OFFSET, y1 + SHADOW_OFFSET, x2 + SHADOW_OFFSET, y2 + SHADOW_OFFSET, Colors.A50);
        context.batcher.box(x1, y1, x2, y2, color);
    }

    @Override
    protected void renderSkin(UIContext context)
    {
        FontRenderer font = context.batcher.getFont();
        String label = font.limitToWidth(this.label.get(), this.area.w - TRACK_W - TRACK_GAP);

        context.batcher.text(label, this.area.x, this.area.my(font.getHeight()), this.color, this.textShadow);

        int x = this.area.ex() - TRACK_W - TRACK_GAP;
        int y = this.area.my();
        int top = y - TRACK_H / 2;
        int track = this.value ? BBSSettings.primaryColor.get() : 0x444444;

        if (this.hover)
        {
            track = this.value ? Colors.mulRGB(track, 0.85F) : 0x3a3a3a;
        }

        float slide = this.getSlide();

        if (slide < 1F)
        {
            /* Fade the track between the two colours while the knob travels */
            track = blend(this.slideFrom ? BBSSettings.primaryColor.get() : 0x444444, track, slide);
        }

        this.renderShadowed(context, x, top, x + TRACK_W, top + TRACK_H, Colors.A100 | track);

        /* Draw the knob, inset so the track stays visible all the way around it */
        int off = x + KNOB_INSET;
        int on = x + TRACK_W - KNOB_W - KNOB_INSET;
        int knobX = Math.round(Lerps.lerp(this.slideFrom ? on : off, this.value ? on : off, slide));

        this.renderShadowed(context, knobX, top + KNOB_INSET,
            knobX + KNOB_W, top + TRACK_H - KNOB_INSET, Colors.WHITE);

        if (!this.isEnabled())
        {
            context.batcher.box(x, top, x + TRACK_W, top + TRACK_H, Colors.A50);

            context.batcher.outlinedIcon(Icons.LOCKED, this.area.ex() - TRACK_W / 2 - TRACK_GAP, y, 0.5F, 0.5F);
        }
    }
}
