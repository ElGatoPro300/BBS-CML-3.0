package mchorse.bbs_mod.ui.framework.elements.context;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.tooltips.ITooltip;
import mchorse.bbs_mod.ui.framework.tooltips.styles.TooltipStyle;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.context.ContextAction;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;

import java.util.List;
import java.util.function.Consumer;

public class UIActionList extends UIList<ContextAction>
{
    private ContextAction hoveredTooltipAction;
    /** The row of the action whose tooltip is shown: the tooltip sits beside it, not at the middle of the whole list */
    private final Area hoveredRow = new Area();

    public UIActionList(Consumer<List<ContextAction>> callback)
    {
        super(callback);
    }

    @Override
    public void render(UIContext context)
    {
        this.hoveredTooltipAction = null;
        super.render(context);
    }

    @Override
    public void renderListElement(UIContext context, ContextAction element, int i, int x, int y, boolean hover, boolean selected)
    {
        int h = this.scroll.scrollItemSize;

        element.render(context, context.batcher.getFont(), x, y, this.area.w, h, hover, selected);

        if (element.separatorBefore && i > 0)
        {
            context.batcher.box(x + 2, y, x + this.area.w - 2, y + 1, 0x22ffffff);
        }

        if (hover && element.tooltip != null)
        {
            this.hoveredTooltipAction = element;
            this.hoveredRow.set(x, y, this.area.w, h);
            context.tooltip.set(context, this);
        }
    }

    @Override
    public void renderTooltip(UIContext context, Area area)
    {
        if (this.hoveredTooltipAction == null || this.hoveredTooltipAction.tooltip == null)
        {
            return;
        }

        new ColoredLabelTooltip(this.hoveredTooltipAction.tooltip, this.hoveredTooltipAction.tooltipColor, this.hoveredRow)
            .renderTooltip(context);
    }

    private static final class ColoredLabelTooltip implements ITooltip
    {
        private final IKey label;
        private final int color;
        private final Area row;
        private final int width = 200;
        private final Direction direction = Direction.RIGHT;

        private ColoredLabelTooltip(IKey label, int color, Area row)
        {
            this.label = label;
            this.color = color;
            this.row = row;
        }

        @Override
        public IKey getLabel()
        {
            return this.label;
        }

        @Override
        public void renderTooltip(UIContext context)
        {
            String text = this.label.get();

            if (text.isEmpty())
            {
                return;
            }

            FontRenderer font = context.batcher.getFont();
            List<String> strings = font.wrap(text, this.width);

            if (strings.isEmpty())
            {
                return;
            }

            TooltipStyle style = TooltipStyle.get();
            Area elementArea = this.row;

            this.layout(context, strings, this.direction, elementArea, Area.SHARED);

            if (Area.SHARED.intersects(elementArea))
            {
                this.layout(context, strings, this.direction.opposite(), elementArea, Area.SHARED);
            }

            Area.SHARED.offset(3);
            style.renderBackground(context, Area.SHARED);
            Area.SHARED.offset(-3);

            for (String line : strings)
            {
                context.batcher.text(line, Area.SHARED.x, Area.SHARED.y, this.color);
                Area.SHARED.y += font.getHeight() + 4;
            }
        }

        private void layout(UIContext context, List<String> strings, Direction dir, Area elementArea, Area targetArea)
        {
            FontRenderer font = context.batcher.getFont();
            int w = strings.size() == 1 ? font.getWidth(strings.get(0)) : this.width;
            int h = (font.getHeight() + 4) * strings.size() - 4;
            int x = elementArea.x(dir.anchorX) - (int) (w * (1 - dir.anchorX)) + 6 * dir.factorX;
            int y = elementArea.y(dir.anchorY) - (int) (h * (1 - dir.anchorY)) + 6 * dir.factorY;

            x = MathUtils.clamp(x, 3, context.menu.width - w - 3);
            y = MathUtils.clamp(y, 3, context.menu.height - h - 3);

            targetArea.set(x, y, w, h);
        }
    }
}
