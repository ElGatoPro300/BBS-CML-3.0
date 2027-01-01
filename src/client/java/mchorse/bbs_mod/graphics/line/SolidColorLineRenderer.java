package mchorse.bbs_mod.graphics.line;

import mchorse.bbs_mod.platform.GuiFill;
import mchorse.bbs_mod.utils.colors.Color;

public class SolidColorLineRenderer implements ILineRenderer
{
    private static SolidColorLineRenderer INSTANCE = new SolidColorLineRenderer();

    private Color color = new Color();

    public static ILineRenderer get(float r, float g, float b, float a)
    {
        return INSTANCE.setColor(r, g, b, a);
    }

    public static ILineRenderer get(Color color)
    {
        return INSTANCE.setColor(color);
    }

    public SolidColorLineRenderer setColor(float r, float g, float b, float a)
    {
        this.color.set(r, g, b, a);

        return this;
    }

    public SolidColorLineRenderer setColor(Color color)
    {
        this.color.copy(color);

        return this;
    }

    @Override
    public void render(GuiFill fill, LinePoint point)
    {
        fill.corner(point.x, point.y, this.color.r, this.color.g, this.color.b, this.color.a);
    }
}
