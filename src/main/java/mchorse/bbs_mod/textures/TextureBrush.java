package mchorse.bbs_mod.textures;

/** Transient tool settings are scoped to one texture workspace. */
public final class TextureBrush
{
    public enum Tool
    {
        BRUSH, ERASER, PICK, FILL, SELECT, MOVE, LINE, RECTANGLE, ELLIPSE, GRADIENT
    }

    public Tool tool = Tool.BRUSH;
    public int size = 1;
    public float opacity = 1F;
    public float softness;
    public boolean circle;
    public boolean alphaLock;
    public boolean mirrorX;
    public boolean mirrorY;
    public boolean grid;
    public boolean onion;

    public void stamp(TextureProject project, int x, int y, int color, boolean erase, PixelRegion selection)
    {
        int width = project.width.get();
        int height = project.height.get();
        int mirrorX = width - 1;
        int mirrorY = height - 1;
        if (project.animated.get())
        {
            int fw = project.frameWidth.get();
            int fh = project.frameHeight.get();
            mirrorX = (x / fw * fw) * 2 + fw - 1;
            mirrorY = (y / fh * fh) * 2 + fh - 1;
        }
        TextureLayer layer = project.layer();

        if (layer.locked.get() || !layer.visible.get())
        {
            return;
        }

        int left = (this.size - 1) / 2;
        int right = this.size / 2;

        for (int dy = -left; dy <= right; dy++)
        {
            for (int dx = -left; dx <= right; dx++)
            {
                float distance = (float) Math.sqrt(dx * dx + dy * dy) / Math.max(0.5F, this.size / 2F);

                if (this.circle && distance > 1F)
                {
                    continue;
                }

                float strength = this.opacity * (this.softness <= 0F ? 1F
                    : Math.min(1F, Math.max(0F, (1F - distance) / this.softness)));
                int px = x + dx;
                int py = y + dy;

                this.write(project, px, py, color, strength, erase, selection);

                if (this.mirrorX && mirrorX - px != px)
                {
                    this.write(project, mirrorX - px, py, color, strength, erase, selection);
                }

                if (this.mirrorY && mirrorY - py != py)
                {
                    this.write(project, px, mirrorY - py, color, strength, erase, selection);

                    if (this.mirrorX && mirrorX - px != px)
                    {
                        this.write(project, mirrorX - px, mirrorY - py, color, strength, erase, selection);
                    }
                }
            }
        }
    }

    private void write(TextureProject project, int x, int y, int color, float strength, boolean erase, PixelRegion selection)
    {
        int width = project.width.get();

        if (x < 0 || y < 0 || x >= width || y >= project.height.get() || (selection != null && !selection.contains(x, y)))
        {
            return;
        }

        int[] pixels = project.layer().pixels.get();
        int index = x + y * width;
        pixels[index] = PixelOperations.blend(pixels[index], color, strength, erase, this.alphaLock);
    }
}
