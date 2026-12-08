package mchorse.bbs_mod.ui.framework.elements.input.color;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Consumer;

/**
 * Color palette grid element displaying clickable color swatches with hover outlines.
 */
public class UIColorPalette extends UIElement
{
    public List<Color> colors;
    public Consumer<Color> callback;
    public int cellSize = 12;

    public UIColorPalette(Consumer<Color> callback)
    {
        super();

        this.callback = callback;
    }

    public UIColorPalette colors(List<Color> colors)
    {
        this.colors = colors;

        return this;
    }

    public UIColorPalette cellSize(int cellSize)
    {
        this.cellSize = cellSize;

        return this;
    }

    public int getHeight(int width)
    {
        return MathUtils.gridRows(this.colors.size(), 1, Math.max(1, width / this.cellSize)) * this.cellSize;
    }

    public boolean hasColor(int index)
    {
        return index >= 0 && index < this.colors.size();
    }

    public int getIndex(UIContext context)
    {
        return this.colors.size() - 1 - this.area.getIndex(context.mouseX, context.mouseY, this.cellSize);
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.area.isInside(context) && context.mouseButton == 0)
        {
            int index = this.getIndex(context);

            if (this.hasColor(index) && this.callback != null)
            {
                this.callback.accept(this.colors.get(index));
            }

            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    public void render(UIContext context)
    {
        int count = this.colors.size();

        if (count > 0)
        {
            int elements = Math.max(1, this.area.w / this.cellSize);

            if (this.area.h > this.cellSize)
            {
                context.batcher.iconArea(Icons.CHECKBOARD, this.area.x, this.area.y, elements * this.cellSize, this.area.h - this.cellSize);
            }

            int lastRow = (count - 1) % elements + 1;
            context.batcher.iconArea(Icons.CHECKBOARD, this.area.x, this.area.ey() - this.cellSize, lastRow * this.cellSize, this.cellSize);

            int hoveredIndex = this.area.isInside(context) ? this.getIndex(context) : -1;
            int hoverX = 0;
            int hoverY = 0;
            boolean hasHover = false;

            for (int i = count - 1, j = 0; i >= 0; i--, j++)
            {
                Color c = this.colors.get(i);
                int x = this.area.x + j % elements * this.cellSize;
                int y = this.area.y + j / elements * this.cellSize;

                UIColorPickerRenderer.renderAlphaPreviewQuad(context.batcher, x, y, x + this.cellSize, y + this.cellSize, c);
                context.batcher.outline(x, y, x + this.cellSize, y + this.cellSize, Colors.A25);

                if (i == hoveredIndex)
                {
                    hoverX = x;
                    hoverY = y;
                    hasHover = true;
                }
            }

            if (hasHover)
            {
                context.batcher.outline(hoverX, hoverY, hoverX + this.cellSize, hoverY + this.cellSize, Colors.WHITE);
            }
        }

        super.render(context);
    }
}
