package mchorse.bbs_mod.ui.utils.context;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.colors.Colors;

public class ColorfulContextAction extends ContextAction
{
    public int color;

    public ColorfulContextAction(Icon icon, IKey label, Runnable runnable, int color)
    {
        super(icon, label, runnable);

        this.color = color;
    }

    @Override
    protected void renderBackground(UIContext context, int x, int y, int w, int h, boolean hover, boolean selected)
    {
        float factor = this.updateHighlight(hover);
        float leftAlpha = 0.22F + 0.38F * factor;
        float rightAlpha = 0.18F * factor;
        int accent = Colors.setA(this.color, 0.85F + 0.15F * factor);
        int left = Colors.setA(this.color, leftAlpha);
        int right = Colors.setA(this.color, rightAlpha);

        context.batcher.box(x, y, x + 2, y + h, accent);
        context.batcher.gradientHBox(x + 2, y, x + w, y + h, left, right);
    }
}
