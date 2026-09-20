package mchorse.bbs_mod.ui.framework.elements.buttons;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.ITextColoring;
import mchorse.bbs_mod.ui.utils.animation.Easing;
import mchorse.bbs_mod.ui.utils.animation.UIAnimation;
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

    public IKey label;
    public int color = Colors.WHITE;
    public boolean textShadow = true;
    public final UIAnimation animation = new UIAnimation(120F, Easing.EASE_OUT_CUBIC);

    public UIToggle(IKey label, Consumer<UIToggle> callback)
    {
        this(label, false, callback);
    }

    public UIToggle(IKey label, boolean value, Consumer<UIToggle> callback)
    {
        super(callback);

        this.label = label;
        this.animation.set(value ? 1F : 0F);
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
        this.animation.setForward(value);

        return this;
    }

    public boolean getValue()
    {
        return this.animation.isForward();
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

    @Override
    protected void click(int mouseWheel)
    {
        this.animation.toggle();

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

        float slide = this.animation.update();
        int targetTrack1 = BBSSettings.primaryColor.get();
        int targetTrack2 = BBSSettings.secondaryColor.get();
        int offTrack = 0x444444;
        int track1 = blend(offTrack, targetTrack1, slide);
        int track2 = blend(offTrack, targetTrack2, slide);

        if (this.hover)
        {
            track1 = this.getValue() ? Colors.mulRGB(track1, 0.85F) : 0x3a3a3a;
            track2 = this.getValue() ? Colors.mulRGB(track2, 0.85F) : 0x3a3a3a;
        }

        context.batcher.box(x + SHADOW_OFFSET, top + SHADOW_OFFSET, x + TRACK_W + SHADOW_OFFSET, top + TRACK_H + SHADOW_OFFSET, Colors.A50);
        context.batcher.gradientHBox(x, top, x + TRACK_W, top + TRACK_H, Colors.A100 | track1, Colors.A100 | track2);

        /* Draw the knob, inset so the track stays visible all the way around it */
        int off = x + KNOB_INSET;
        int on = x + TRACK_W - KNOB_W - KNOB_INSET;
        int knobX = Math.round(Lerps.lerp(off, on, slide));

        this.renderShadowed(context, knobX, top + KNOB_INSET,
            knobX + KNOB_W, top + TRACK_H - KNOB_INSET, Colors.WHITE);

        if (!this.isEnabled())
        {
            context.batcher.box(x, top, x + TRACK_W, top + TRACK_H, Colors.A50);

            context.batcher.outlinedIcon(Icons.LOCKED, this.area.ex() - TRACK_W / 2 - TRACK_GAP, y, 0.5F, 0.5F);
        }
    }
}
