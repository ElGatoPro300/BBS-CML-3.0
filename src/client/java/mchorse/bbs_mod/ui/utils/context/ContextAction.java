package mchorse.bbs_mod.ui.utils.context;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.animation.Easing;
import mchorse.bbs_mod.ui.utils.animation.UIAnimation;
import mchorse.bbs_mod.ui.utils.animation.UIAnimations;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.colors.Colors;

public class ContextAction
{
    public Icon icon;
    public IKey label;
    public Runnable runnable;

    public IKey keyCategory;
    public int[] keys;
    public int order = -1;
    /** A thin line over the row, to tell the group it opens from the one before. */
    public boolean separatorBefore;
    public boolean enabled = true;
    public boolean ellipsize;
    /** A row with no icon: the label starts near the left edge instead of after the room of the icon. */
    public boolean noIcon;
    public IKey tooltip;
    public int tooltipColor = Colors.WHITE;
    private final UIAnimation highlight = new UIAnimation(UIAnimations.DURATION, Easing.EASE_OUT_CUBIC);

    public ContextAction(Icon icon, IKey label, Runnable runnable)
    {
        this.icon = icon;
        this.label = label;
        this.runnable = runnable;
    }

    public ContextAction enabled(boolean enabled)
    {
        this.enabled = enabled;

        return this;
    }

    public boolean isEnabled()
    {
        return this.enabled;
    }

    public ContextAction withoutIcon()
    {
        this.noIcon = true;

        return this;
    }

    public ContextAction ellipsize()
    {
        this.ellipsize = true;

        return this;
    }

    public ContextAction tooltip(IKey tooltip)
    {
        this.tooltip = tooltip;

        return this;
    }

    public ContextAction tooltip(IKey tooltip, int color)
    {
        this.tooltip = tooltip;
        this.tooltipColor = color;

        return this;
    }

    public ContextAction key(IKey keyCategory, int... keys)
    {
        this.keyCategory = keyCategory;

        return this.key(keys);
    }

    public ContextAction key(int... keys)
    {
        this.keys = keys;

        return this;
    }

    public ContextAction separatorBefore()
    {
        this.separatorBefore = true;

        return this;
    }

    public ContextAction order(int order)
    {
        this.order = order;

        return this;
    }

    /**
     * Whether picking this closes the menu it lives in. True for anything that carries
     * out an action; a row that opens a menu of its own has to keep its parent up, or
     * the cascade takes the child down with it the moment it is created.
     */
    public boolean closesMenu()
    {
        return true;
    }

    public int getWidth(FontRenderer font)
    {
        return (this.noIcon ? 16 : 28) + font.getWidth(this.label.get());
    }

    public void render(UIContext context, FontRenderer font, int x, int y, int w, int h, boolean hover, boolean selected)
    {
        this.renderBackground(context, x, y, w, h, hover && this.enabled, selected);

        int iconColor = this.enabled ? Colors.WHITE : 0x80ffffff;
        int textColor = this.enabled ? Colors.WHITE : 0x80ffffff;

        int textX = this.noIcon ? x + 8 : x + 22;
        String label = this.ellipsize ? font.limitToWidth(this.label.get(), w - (textX - x)) : this.label.get();

        if (!this.noIcon)
        {
            context.batcher.icon(this.icon, iconColor, x + 2, y + h / 2, 0, 0.5F);
        }

        context.batcher.text(label, textX, y + (h - font.getHeight()) / 2 + 1, textColor, false);
    }

    protected float updateHighlight(boolean hover)
    {
        this.highlight.setForward(hover);

        return this.highlight.update();
    }

    protected void renderBackground(UIContext context, int x, int y, int w, int h, boolean hover, boolean selected)
    {
        float factor = this.updateHighlight(hover);

        if (factor > 0F)
        {
            int c1 = Colors.setA(BBSSettings.primaryColor.get(), Colors.getA(Colors.A50) * factor);
            int c2 = Colors.setA(BBSSettings.secondaryColor.get(), Colors.getA(Colors.A50) * factor);

            context.batcher.gradientHBox(x, y, x + w, y + h, c1, c2);
        }
    }
}
