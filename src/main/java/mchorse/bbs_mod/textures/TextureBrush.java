package mchorse.bbs_mod.textures;

import mchorse.bbs_mod.resources.Link;

import java.util.Random;

/** Transient tool settings are scoped to one texture workspace. */
public final class TextureBrush
{
    public enum Tool
    {
        BRUSH, ERASER, PICK, FILL, SELECT, MOVE, LINE, RECTANGLE, ELLIPSE, GRADIENT, SHADE, NOISE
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
    public boolean pixelPerfect;
    /** Whether the rectangle and the ellipse are filled instead of drawn as an outline. */
    public boolean filled;
    /** The image that is laid over the canvas to draw after, and how much of it shows. */
    public Link reference;
    public float referenceOpacity = 0.4F;
    public boolean referenceVisible = true;

    private final Random random = new Random();
    private int[] strokeBase;
    private int[] trail;

    /** Starts a freehand stroke: what the layer held is kept, so that the pixel-perfect mode can give a pixel back. */
    public void beginStroke(TextureProject project)
    {
        this.trail = null;
        this.strokeBase = this.pixelPerfect && this.size == 1 && !this.mirrorX && !this.mirrorY ? project.layer().pixels.get().clone() : null;
    }

    public void endStroke()
    {
        this.strokeBase = null;
        this.trail = null;
    }

    /**
     * Keeps a one pixel line thin: when the new point and the one before the last are diagonal neighbours and the last one sits at a corner
     * between them, the last one is not needed, so it gets what it held before the stroke.
     */
    private void thin(TextureProject project, int x, int y)
    {
        if (this.trail != null && this.trail.length == 4)
        {
            int ox = this.trail[0];
            int oy = this.trail[1];
            int lx = this.trail[2];
            int ly = this.trail[3];

            if (Math.abs(x - ox) == 1 && Math.abs(y - oy) == 1 && Math.abs(lx - x) + Math.abs(ly - y) == 1 && Math.abs(lx - ox) + Math.abs(ly - oy) == 1)
            {
                int index = lx + ly * project.width.get();

                project.layer().pixels.get()[index] = this.strokeBase[index];
                this.trail[2] = x;
                this.trail[3] = y;

                return;
            }

            this.trail[0] = lx;
            this.trail[1] = ly;
            this.trail[2] = x;
            this.trail[3] = y;

            return;
        }

        this.trail = this.trail == null ? new int[] {x, y} : new int[] {this.trail[0], this.trail[1], x, y};
    }

    public void stamp(TextureProject project, int x, int y, int color, boolean erase, PixelRegion selection)
    {
        if (this.strokeBase != null && (this.tool == Tool.BRUSH || this.tool == Tool.ERASER) && x >= 0 && y >= 0 && x < project.width.get() && y < project.height.get())
        {
            this.thin(project, x, y);
        }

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
        if (this.tool == Tool.SHADE)
        {
            pixels[index] = PixelOperations.shade(pixels[index], erase, strength);
        }
        else if (this.tool == Tool.NOISE)
        {
            pixels[index] = PixelOperations.noise(pixels[index], strength, this.random);
        }
        else
        {
            pixels[index] = PixelOperations.blend(pixels[index], color, strength, erase, this.alphaLock);
        }
    }
}
