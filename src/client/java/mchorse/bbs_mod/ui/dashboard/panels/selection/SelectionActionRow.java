package mchorse.bbs_mod.ui.dashboard.panels.selection;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Supplier;

/**
 * A row in the actions column: icon, label, greyed out when it cannot be used.
 */
public class SelectionActionRow extends UIElement
{
    private final Icon icon;
    private final IKey label;
    private final Runnable callback;
    private final Supplier<Boolean> enabled;

    public SelectionActionRow(Icon icon, IKey label, Runnable callback, Supplier<Boolean> enabled)
    {
        this.icon = icon;
        this.label = label;
        this.callback = callback;
        this.enabled = enabled;

        this.h(SelectionLayout.ROW_H);
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.area.isInside(context) && this.enabled.get())
        {
            this.callback.run();
            UIUtils.playClick();

            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    public void render(UIContext context)
    {
        boolean on = this.enabled.get();
        boolean hover = on && this.area.isInside(context);

        if (hover)
        {
            this.area.render(context.batcher, Colors.A25);
        }

        int color = on ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.35F);

        context.batcher.icon(this.icon, color, this.area.x + SelectionLayout.CONTENT_X, this.area.my(), 0F, 0.5F);
        context.batcher.text(this.label.get(), this.area.x + SelectionLayout.CONTENT_X + SelectionLayout.ICON_SIZE,
            this.area.my() - context.batcher.getFont().getHeight() / 2, color);

        super.render(context);
    }
}
