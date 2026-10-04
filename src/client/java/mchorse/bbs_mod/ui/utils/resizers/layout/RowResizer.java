package mchorse.bbs_mod.ui.utils.resizers.layout;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.resizers.AutomaticResizer;
import mchorse.bbs_mod.ui.utils.resizers.ChildResizer;
import mchorse.bbs_mod.ui.utils.resizers.IResizer;
import mchorse.bbs_mod.utils.ResponsiveRowLayout;

import java.util.List;

public class RowResizer extends AutomaticResizer
{
    private int i;
    private int x;
    private int w;
    private int count;

    /**
     * Preferred element to use in the row for the width adjustments caused by
     * integer arithmetics, -1 = to the size() / 2
     */
    private int preferred = -1;

    /**
     * Default width for row elements if not specified by resizer
     */
    private int width;

    /**
     * Whether the area should be resized according to the sum or row elements
     */
    private boolean resize;

    /**
     * Whether the elements would be placed from right to left
     */
    private boolean reverse;

    private boolean responsive;
    private boolean scroll;
    private int[][] wrapped;

    public static RowResizer apply(UIElement element, int margin)
    {
        RowResizer resizer = new RowResizer(element, margin);

        element.post(resizer);

        return resizer;
    }

    protected RowResizer(UIElement parent, int margin)
    {
        super(parent, margin);
    }

    public RowResizer responsive()
    {
        this.responsive = true;

        return this;
    }

    public RowResizer preferred(int index)
    {
        this.preferred = index;

        return this;
    }

    public RowResizer width(int width)
    {
        this.width = width;

        return this;
    }

    public RowResizer resize()
    {
        this.resize = true;

        return this;
    }

    public RowResizer reverse()
    {
        this.reverse = true;

        return this;
    }

    @Override
    public void apply(Area area)
    {
        List<ChildResizer> resizers = this.getResizers();

        this.wrapped = this.measureWrapped(resizers);

        this.i = this.x = this.w = 0;
        this.count = resizers.size();

        for (ChildResizer resizer : resizers)
        {
            int w = Math.max(resizer.resizer == null ? 0 : resizer.resizer.getW(), 0);

            if (w > 0)
            {
                this.w += w;
                this.count --;
            }
        }
    }

    @Override
    public void apply(Area area, IResizer resizer, ChildResizer child)
    {
        /* A containing column may have assigned the row's width after its initial pass. */
        if (this.i == 0)
        {
            this.wrapped = this.measureWrapped(this.getResizers());
        }

        if (this.wrapped != null)
        {
            int[] cell = this.wrapped[this.i ++];
            int x = this.reverse ? this.parent.area.w - this.padding - cell[0] - cell[2] : this.padding + cell[0];

            area.set(this.parent.area.x + x + child.element.margin.left,
                this.parent.area.y + this.padding + cell[1] + child.element.margin.top,
                Math.max(1, cell[2] - child.element.margin.horizontal()),
                Math.max(1, cell[3] - child.element.margin.vertical()));

            return;
        }

        List<ChildResizer> resizers = this.getResizers();
        int c = resizers.size();
        int original = this.parent.area.w - this.padding * 2 - this.margin * (c - 1);
        int w = this.count > 0 ? (original - this.w) / this.count : 0;
        int x = this.parent.area.x + this.padding + this.x + child.element.margin.left;

        /* If it's reverse, start adding from the right side */
        if (this.reverse)
        {
            x = this.parent.area.ex() - this.padding - this.x - child.element.margin.right;
        }

        /* If resizer specifies its custom width, use that one instead */
        int cw = resizer == null ? 0 : resizer.getW();
        int ch = resizer == null ? this.height : resizer.getH();

        if (this.width > 0)
        {
            cw = this.width;
        }

        cw = cw > 0 ? cw : w;

        /* Readjust the middle element width to balance out int imprecision */
        int preferred = this.preferred == -1 ? c / 2 : this.preferred;

        if (this.i == preferred && !this.resize && this.width <= 0)
        {
            int diff = original - this.w - w * this.count;

            if (diff > 0)
            {
                cw += diff;
            }
        }

        /* Subtract the width from the X position */
        if (this.reverse)
        {
            x -= cw;
        }

        area.set(x, this.parent.area.y + this.padding + child.element.margin.top, cw, ch > 0 ? ch : this.parent.area.h - this.padding * 2);

        this.x += cw + this.margin + child.element.margin.horizontal();
        this.i ++;
    }

    @Override
    public int getW()
    {
        if (this.resize && !this.scroll)
        {
            List<ChildResizer> resizers = this.getResizers();
            int w = resizers.isEmpty() ? 0 : -this.margin;

            for (ChildResizer resizer : resizers)
            {
                int cw = resizer.resizer == null ? 0 : resizer.resizer.getW();

                if (cw == 0 && this.width > 0)
                {
                    cw = this.width;
                }

                w += Math.max(cw, 0) + this.margin + resizer.element.margin.horizontal();
            }

            return w + this.padding * 2;
        }

        return 0;
    }

    @Override
    public int getH()
    {
        List<ChildResizer> resizers = this.getResizers();
        int[][] cells = this.measureWrapped(resizers);

        if (cells != null)
        {
            int height = 0;

            for (int[] cell : cells)
            {
                height = Math.max(height, cell[1] + cell[3]);
            }

            return height + this.padding * 2;
        }

        int h = 0;

        for (ChildResizer child : resizers)
        {
            h = Math.max(h, child.resizer == null ? 0 : child.resizer.getH() + child.element.margin.vertical());
        }

        if (h == 0)
        {
            h = this.height;
        }

        return h + this.padding * 2;
    }

    private int[][] measureWrapped(List<ChildResizer> children)
    {
        if (!this.responsive || this.resize || !BBSSettings.responsiveInterfaceLayout.get() || children.isEmpty() || this.parent.area.w <= 0)
        {
            return null;
        }

        int available = Math.max(1, this.parent.area.w - this.padding * 2);
        int required = this.margin * (children.size() - 1);
        int[] widths = new int[children.size()];
        int[] heights = new int[children.size()];

        for (int i = 0; i < children.size(); i++)
        {
            ChildResizer child = children.get(i);
            int width = this.width > 0 ? this.width : child.resizer == null ? 0 : child.resizer.getW();
            int height = child.resizer == null ? 0 : child.resizer.getH();

            widths[i] = width > 0 ? width + child.element.margin.horizontal() : 0;
            heights[i] = Math.max(1, height > 0 ? height : this.height) + child.element.margin.vertical();
            required += width > 0 ? widths[i] : 56 + child.element.margin.horizontal();
        }

        return required > available ? ResponsiveRowLayout.measure(available, this.margin, 56, widths, heights) : null;
    }
    public RowResizer scroll()
    {
        this.resize = true;
        this.scroll = true;

        return this;
    }

    @Override
    public void postApply(Area area)
    {
        if (this.scroll && this.parent.area.scroll != null && this.parent.area.scroll.direction == ScrollDirection.HORIZONTAL)
        {
            this.parent.area.scroll.scrollSize = Math.max(0, this.x - this.margin + this.padding * 2);
            this.parent.area.scroll.clamp();
        }
    }


}
