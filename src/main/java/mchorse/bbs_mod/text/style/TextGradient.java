package mchorse.bbs_mod.text.style;

/** Where the second color of a text takes over the first one, over the box of the whole text. */
public final class TextGradient
{
    public static final int NONE = 0;
    public static final int RADIAL = 2;

    private final boolean radial;
    private final float centerX;
    private final float centerY;
    private final float x;
    private final float y;

    /** @param angle in degrees: 0 goes to the right and 90 down */
    public TextGradient(int type, float angle, float width, float height)
    {
        float cos = (float) Math.cos(Math.toRadians(angle));
        float sin = (float) Math.sin(Math.toRadians(angle));
        float extent = Math.max(1.0E-3F, Math.abs(width * cos) + Math.abs(height * sin));

        this.radial = type == RADIAL;
        this.centerX = width / 2F;
        this.centerY = height / 2F;
        this.x = this.radial ? 2F / Math.max(1.0E-3F, width) : cos / extent;
        this.y = this.radial ? 2F / Math.max(1.0E-3F, height) : sin / extent;
    }

    /** @return 0 for the first color, 1 for the second one */
    public float at(float x, float y)
    {
        float dx = (x - this.centerX) * this.x;
        float dy = (y - this.centerY) * this.y;
        float value = this.radial ? (float) Math.sqrt(dx * dx + dy * dy) : 0.5F + dx + dy;

        return Math.max(0F, Math.min(1F, value));
    }
}
