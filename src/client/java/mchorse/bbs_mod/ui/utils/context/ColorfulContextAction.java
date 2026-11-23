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

        /* Only the tint counts: the alpha of each layer is set below, so an opaque color would paint every layer solid */
        this.color = color & Colors.RGB;
    }

    @Override
    protected void renderBackground(UIContext context, int x, int y, int w, int h, boolean hover, boolean selected)
    {
        /* A disabled action keeps its color, fainter */
        float dim = this.enabled ? 1F : 0.5F;
        float factor = this.updateHighlight(hover && this.enabled);
        float leftAlpha = (0.22F + 0.38F * factor) * dim;
        float rightAlpha = 0.18F * factor * dim;
        int accent = Colors.setA(this.color, (0.85F + 0.15F * factor) * dim);
        int left = Colors.setA(this.color, leftAlpha);
        int right = Colors.setA(this.color, rightAlpha);

        context.batcher.box(x, y, x + 2, y + h, accent);
        context.batcher.gradientHBox(x + 2, y, x + w, y + h, left, right);
    }
}
