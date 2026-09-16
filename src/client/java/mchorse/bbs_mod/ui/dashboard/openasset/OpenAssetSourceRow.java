package mchorse.bbs_mod.ui.dashboard.openasset;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.colors.Colors;

/** One source down the left, marked the way a category in the settings window is. */
public class OpenAssetSourceRow extends UIElement
{
    private final OpenAssetSourceHost host;
    private final Icon icon;
    private final IKey label;
    private final OpenAssetSource source;

    public OpenAssetSourceRow(OpenAssetSourceHost host, Icon icon, IKey label, OpenAssetSource source)
    {
        this.host = host;
        this.icon = icon;
        this.label = label;
        this.source = source;

        this.h(OpenAssetLayout.SOURCE_H);
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (context.mouseButton != 0 || !this.area.isInside(context))
        {
            return super.subMouseClicked(context);
        }

        UIUtils.playClick();
        this.host.setSource(this.source);

        return true;
    }

    @Override
    public void render(UIContext context)
    {
        boolean current = this.source == this.host.currentSource();
        boolean hover = this.area.isInside(context);
        FontRenderer font = context.batcher.getFont();

        if (current)
        {
            int color = BBSSettings.primaryColor.get();

            context.batcher.box(this.area.x, this.area.y, this.area.x + OpenAssetLayout.MARK_W, this.area.ey(),
                Colors.A100 | color);
            context.batcher.gradientHBox(this.area.x + OpenAssetLayout.MARK_W, this.area.y, this.area.ex(), this.area.ey(),
                Colors.A50 | color, color);
        }
        else if (hover)
        {
            this.area.render(context.batcher, Colors.A25);
        }

        int text = current || hover ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.75F);

        context.batcher.icon(this.icon, text, this.area.x + OpenAssetLayout.PADDING, this.area.my(), 0F, 0.5F);
        context.batcher.text(this.label.get(), this.area.x + OpenAssetLayout.PADDING + OpenAssetLayout.ROW_H,
            this.area.my() - font.getHeight() / 2, text);

        super.render(context);
    }
}
