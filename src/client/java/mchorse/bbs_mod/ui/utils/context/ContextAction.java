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
    private final UIAnimation highlight = new UIAnimation(UIAnimations.DURATION, Easing.EASE_OUT_CUBIC);

    public ContextAction(Icon icon, IKey label, Runnable runnable)
    {
        this.icon = icon;
        this.label = label;
        this.runnable = runnable;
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
        return 28 + font.getWidth(this.label.get());
    }

    public void render(UIContext context, FontRenderer font, int x, int y, int w, int h, boolean hover, boolean selected)
    {
        this.renderBackground(context, x, y, w, h, hover, selected);

        context.batcher.icon(this.icon, x + 2, y + h / 2, 0, 0.5F);
        context.batcher.text(this.label.get(), x + 22, y + (h - font.getHeight()) / 2 + 1, Colors.WHITE, false);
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
