package mchorse.bbs_mod.ui.framework.elements.buttons;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.ITextColoring;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Consumer;

public class UIButton extends UIClickable<UIButton> implements ITextColoring
{
    public IKey label;

    public int textColor = Colors.WHITE;
    public boolean textShadow = true;

    public boolean custom;
    public int customColor;
    public int customHighlightColor;
    public boolean background = true;

    public UIButton(IKey label, Consumer<UIButton> callback)
    {
        super(callback);

        this.label = label;
        this.h(UIConstants.CONTROL_HEIGHT);
    }

    public UIButton color(int color)
    {
        this.custom = true;
        this.customColor = color & Colors.RGB;
        this.customHighlightColor = this.customColor;

        return this;
    }

    public UIButton color(int color, int highlightColor)
    {
        this.custom = true;
        this.customColor = color;
        this.customHighlightColor = highlightColor;

        return this;
    }

    public UIButton textColor(int color, boolean shadow)
    {
        this.textColor = color;
        this.textShadow = shadow;

        return this;
    }

    public UIButton background(boolean background)
    {
        this.background = background;

        return this;
    }

    @Override
    public void setColor(int color, boolean shadow)
    {
        this.textColor = color;
        this.textShadow = shadow;
    }

    @Override
    protected UIButton get()
    {
        return this;
    }

    @Override
    protected void renderSkin(UIContext context)
    {
        int textColor = this.textColor;
        boolean textShadow = this.textShadow;

        if (this.background)
        {
            if (this.custom)
            {
                int color = this.hover ? this.customHighlightColor : this.customColor;

                this.area.render(context.batcher, color);
            }
            else
            {
                int base1 = BBSSettings.primaryColor.get() | Colors.A100;
                int base2 = BBSSettings.secondaryColor.get() | Colors.A100;

                float[] span = this.getGroupSpan();
                int c1 = lerpColor(base1, base2, span[0]);
                int c2 = lerpColor(base1, base2, span[1]);

                if (this.hover)
                {
                    c1 = Colors.mulRGB(c1, 0.85F);
                    c2 = Colors.mulRGB(c2, 0.85F);
                }

                context.batcher.gradientHBox(this.area.x, this.area.y, this.area.ex(), this.area.ey(), c1, c2);

                if (span[2] > 0.5F)
                {
                    context.batcher.box(this.area.ex() - 1, this.area.y, this.area.ex(), this.area.ey(), 0x33000000);
                }

                if (this.textColor == Colors.WHITE)
                {
                    int r = ((c1 >> 16 & 0xff) + (c2 >> 16 & 0xff)) / 2;
                    int g = ((c1 >> 8 & 0xff) + (c2 >> 8 & 0xff)) / 2;
                    int b = ((c1 & 0xff) + (c2 & 0xff)) / 2;
                    int lum = (30 * r + 59 * g + 11 * b) / 100;

                    if (lum > 140)
                    {
                        textColor = 0xff111116;
                        textShadow = false;
                    }
                }
            }
        }

        FontRenderer font = context.batcher.getFont();
        String label = font.limitToWidth(this.label.get(), this.area.w - 4);
        int x = this.area.mx(font.getWidth(label));
        int y = this.area.my(font.getHeight());

        context.batcher.text(label, x, y, Colors.mulRGB(textColor, this.hover ? 0.9F : 1F), textShadow);

        this.renderLockedArea(context);
    }

    private static int lerpColor(int a, int b, float t)
    {
        int r1 = (a >> 16) & 0xff;
        int g1 = (a >> 8) & 0xff;
        int b1 = a & 0xff;
        int a1 = (a >> 24) & 0xff;

        int r2 = (b >> 16) & 0xff;
        int g2 = (b >> 8) & 0xff;
        int b2 = b & 0xff;
        int a2 = (b >> 24) & 0xff;

        int r = (int) (r1 + (r2 - r1) * t);
        int g = (int) (g1 + (g2 - g1) * t);
        int bl = (int) (b1 + (b2 - b1) * t);
        int al = (int) (a1 + (a2 - a1) * t);

        return (al << 24) | (r << 16) | (g << 8) | bl;
    }

    private float[] getGroupSpan()
    {
        if (this.parent == null)
        {
            return new float[] {0F, 1F, 0F};
        }

        int minX = this.area.x;
        int maxX = this.area.ex();
        boolean hasRightNeighbor = false;

        for (IUIElement child : this.parent.getChildren())
        {
            if (child instanceof UIButton && child != this)
            {
                UIButton other = (UIButton) child;

                if (!other.isVisible() || !other.background)
                {
                    continue;
                }

                if (Math.abs(other.area.y - this.area.y) <= 2 && Math.abs(other.area.h - this.area.h) <= 2)
                {
                    if (Math.abs(other.area.ex() - minX) <= 1)
                    {
                        minX = Math.min(minX, other.area.x);
                    }
                    if (Math.abs(other.area.x - maxX) <= 1)
                    {
                        maxX = Math.max(maxX, other.area.ex());
                    }
                    if (Math.abs(other.area.x - this.area.ex()) <= 1)
                    {
                        hasRightNeighbor = true;
                    }
                }
            }
        }

        boolean changed = true;

        while (changed)
        {
            changed = false;

            for (IUIElement child : this.parent.getChildren())
            {
                if (child instanceof UIButton)
                {
                    UIButton other = (UIButton) child;

                    if (!other.isVisible() || !other.background)
                    {
                        continue;
                    }

                    if (Math.abs(other.area.y - this.area.y) <= 2 && Math.abs(other.area.h - this.area.h) <= 2)
                    {
                        if (Math.abs(other.area.ex() - minX) <= 1 && other.area.x < minX)
                        {
                            minX = other.area.x;
                            changed = true;
                        }
                        if (Math.abs(other.area.x - maxX) <= 1 && other.area.ex() > maxX)
                        {
                            maxX = other.area.ex();
                            changed = true;
                        }
                    }
                }
            }
        }

        int totalW = maxX - minX;

        if (totalW <= this.area.w)
        {
            return new float[] {0F, 1F, 0F};
        }

        float t1 = (this.area.x - minX) / (float) totalW;
        float t2 = (this.area.ex() - minX) / (float) totalW;

        return new float[] {t1, t2, hasRightNeighbor ? 1F : 0F};
    }
}
