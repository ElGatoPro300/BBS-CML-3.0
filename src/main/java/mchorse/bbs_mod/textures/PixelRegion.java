package mchorse.bbs_mod.textures;

public record PixelRegion(int x, int y, int width, int height)
{
    public boolean contains(int px, int py)
    {
        return px >= this.x && py >= this.y && px < this.x + this.width && py < this.y + this.height;
    }

    public static PixelRegion between(int x1, int y1, int x2, int y2, int width, int height)
    {
        int left = Math.max(0, Math.min(x1, x2));
        int top = Math.max(0, Math.min(y1, y2));
        int right = Math.min(width, Math.max(x1, x2) + 1);
        int bottom = Math.min(height, Math.max(y1, y2) + 1);

        return new PixelRegion(left, top, Math.max(0, right - left), Math.max(0, bottom - top));
    }
}
