package mchorse.bbs_mod.utils.panorama;

import java.util.Locale;

/**
 * How six square views make a 360° picture: the size of each one, where it looks and its place in the sheet that the encoder unfolds. Zero-UI.
 */
public final class PanoramaLayout
{
    public static final int COLUMNS = 3;
    public static final int ROWS = 2;

    /** What is drawn around each view and then cut off, on each side: what a shader does near the edges of the picture stays out of it. */
    private static final float MARGIN = 1F / 16F;
    private static final int STEP = 16;

    /** Right, left, up, down, front and back, in the order they have in the sheet. */
    public enum Side
    {
        RIGHT(90F, 0F), LEFT(-90F, 0F), UP(0F, -90F), DOWN(0F, 90F), FRONT(0F, 0F), BACK(180F, 0F);

        public final float yaw;
        public final float pitch;

        Side(float yaw, float pitch)
        {
            this.yaw = yaw;
            this.pitch = pitch;
        }

        public int column()
        {
            return this.ordinal() % COLUMNS;
        }

        /** From the top. */
        public int row()
        {
            return this.ordinal() / COLUMNS;
        }
    }

    /** The size of the video. */
    public final int width;
    public final int height;
    /** The side of each view in the sheet. */
    public final int side;
    /** What is cut off on each side of a view. */
    public final int margin;

    /** @param width the width of the video; it is always twice as wide as it is high */
    public PanoramaLayout(int width)
    {
        this.width = Math.max(STEP * 4, width / 4 * 4);
        this.height = this.width / 2;
        /* As many pixels in the middle of a view as the video has there */
        this.side = Math.ceilDiv((int) Math.ceil(this.width / Math.PI), STEP) * STEP;
        this.margin = Math.round(this.side * MARGIN);
    }

    /** The side of each view as it is drawn. */
    public int drawnSide()
    {
        return this.side + this.margin * 2;
    }

    /** The angle that is drawn, so that what is left of it is 90 degrees. */
    public float fov()
    {
        return (float) Math.toDegrees(Math.atan((double) this.drawnSide() / this.side) * 2D);
    }

    public int sheetWidth()
    {
        return this.side * COLUMNS;
    }

    public int sheetHeight()
    {
        return this.side * ROWS;
    }

    /** What the encoder does with the sheet, once it is the right way up. */
    public String filter()
    {
        return String.format(Locale.ROOT, "v360=c3x2:e:in_forder=rludfb:interp=cubic:w=%d:h=%d", this.width, this.height);
    }
}
