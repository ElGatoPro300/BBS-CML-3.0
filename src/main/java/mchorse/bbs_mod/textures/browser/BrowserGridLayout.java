package mchorse.bbs_mod.textures.browser;

/** Content coordinates shared by hit testing, rendering, marquee and keyboard navigation. */
public record BrowserGridLayout(int width, int cellSize, boolean rows, boolean details)
{
    public static final int GAP = 6;
    public static final int PADDING = 6;
    public static final int ROW_HEIGHT = 24;

    public int columns()
    {
        return this.rows ? 1 : Math.max(1, (this.width - PADDING * 2 + GAP) / (this.cellSize + GAP));
    }

    public int header()
    {
        return this.details ? ROW_HEIGHT : 0;
    }

    public int itemWidth()
    {
        return this.rows ? Math.max(1, this.width - PADDING * 2) : this.cellSize;
    }

    public int itemHeight()
    {
        return this.rows ? ROW_HEIGHT : this.cellSize;
    }

    public int stride()
    {
        return this.itemHeight() + (this.rows ? 0 : GAP);
    }

    public int x(int index)
    {
        return PADDING + index % this.columns() * (this.cellSize + GAP);
    }

    public int y(int index)
    {
        return PADDING + this.header() + index / this.columns() * this.stride();
    }

    public int height(int count)
    {
        return PADDING * 2 + this.header() + (count + this.columns() - 1) / this.columns() * this.stride();
    }

    public int indexAt(int x, int y, int count)
    {
        x -= PADDING;
        y -= PADDING + this.header();

        if (x < 0 || y < 0 || x >= this.width - PADDING * 2)
        {
            return -1;
        }

        int column = this.rows ? 0 : x / (this.cellSize + GAP);
        int index = y / this.stride() * this.columns() + column;

        if (column >= this.columns() || (!this.rows && x % (this.cellSize + GAP) >= this.cellSize)
            || y % this.stride() >= this.itemHeight() || index >= count)
        {
            return -1;
        }

        return index;
    }

    public boolean intersects(int index, int x1, int y1, int x2, int y2)
    {
        return this.x(index) < Math.max(x1, x2) && this.x(index) + this.itemWidth() > Math.min(x1, x2)
            && this.y(index) < Math.max(y1, y2) && this.y(index) + this.itemHeight() > Math.min(y1, y2);
    }
}
