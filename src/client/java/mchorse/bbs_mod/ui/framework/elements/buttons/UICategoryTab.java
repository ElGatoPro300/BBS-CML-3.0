package mchorse.bbs_mod.ui.framework.elements.buttons;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.BooleanSupplier;

/** One tab of a bar of categories: its icon and its name, or only the icon while the tab is too narrow for a name. */
public class UICategoryTab extends UIIcon
{
    private static final int LABEL_WIDTH = 62;

    private final Icon icon;
    private final IKey label;
    private final BooleanSupplier selected;

    public UICategoryTab(Icon icon, IKey label, IKey tooltip, BooleanSupplier selected, Runnable select)
    {
        super(icon, (b) -> select.run());

        this.icon = icon;
        this.label = label;
        this.selected = selected;
        this.tooltip(tooltip, Direction.BOTTOM);
    }

    @Override
    protected void renderSkin(UIContext context)
    {
        boolean selected = this.selected.getAsBoolean();
        int color = selected || this.hover ? Colors.WHITE : 0xffaab3c2;

        if (selected || this.hover)
        {
            this.area.render(context.batcher, selected ? Colors.setA(BBSSettings.primaryColor.get(), 0.22F) : Colors.A12);
        }

        context.batcher.box(this.area.ex() - 1, this.area.y + 4, this.area.ex(), this.area.ey() - 4, Colors.A12);

        if (this.area.w < LABEL_WIDTH)
        {
            context.batcher.icon(this.icon, color, this.area.mx(), this.area.my(), 0.5F, 0.5F);
        }
        else
        {
            FontRenderer font = context.batcher.getFont();
            String label = font.limitToWidth(this.label.get(), this.area.w - 26);

            context.batcher.icon(this.icon, color, this.area.x + 3, this.area.my(), 0F, 0.5F);
            context.batcher.textShadow(label, this.area.x + 22, this.area.my() - font.getHeight() / 2, color);
        }
    }
}
