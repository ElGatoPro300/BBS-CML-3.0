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
            float hover = this.getHoverFactor();

            if (this.custom)
            {
                UISurfaceControl.renderButton(context, this.area, this.customColor, this.customHighlightColor, hover, false, true);
            }
            else
            {
                int base1 = BBSSettings.primaryColor.get();
                int base2 = BBSSettings.secondaryColor.get();

                float[] span = this.getGroupSpan();
                int c1 = Colors.interpolate(Colors.A100 | base1, Colors.A100 | base2, span[0]);
                int c2 = Colors.interpolate(Colors.A100 | base1, Colors.A100 | base2, span[1]);

                UISurfaceControl.renderButton(context, this.area, c1, c2, hover, span[2] > 0.5F, false);
            }

            if (this.textColor == Colors.WHITE && BBSSettings.lightSurfaces() && !BBSSettings.isSurfaceBlur())
            {
                textColor = 0xff111116;
                textShadow = false;
            }
        }

        FontRenderer font = context.batcher.getFont();
        String label = font.limitToWidth(this.label.get(), this.area.w - 4);
        int x = this.area.mx(font.getWidth(label));
        int y = this.area.my(font.getHeight());

        context.batcher.text(label, x, y, Colors.mulRGB(textColor, 1F - 0.1F * this.getHoverFactor()), textShadow);

        this.renderLockedArea(context);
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
