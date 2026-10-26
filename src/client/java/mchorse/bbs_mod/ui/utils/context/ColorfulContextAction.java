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
        /* Hover tints the whole row with the action's own color */
        if (hover)
        {
            int rgb = this.color & Colors.RGB;

            context.batcher.gradientHBox(x, y, x + w, y + h, Colors.A75 | rgb, Colors.A25 | rgb);
        }

        int bar = this.enabled ? (Colors.A100 | this.color) : (Colors.A50 | this.color);
        int soft = this.enabled ? (Colors.A25 | this.color) : (Colors.A12 | (this.color & Colors.RGB));
        int hard = this.enabled ? this.color : (this.color & Colors.RGB);

        context.batcher.box(x, y, x + 2, y + h, bar);
        context.batcher.gradientHBox(x + 2, y, x + 24, y + h, soft, hard);
    }
}
