package mchorse.bbs_mod.text.style;

import java.util.ArrayList;
import java.util.List;

/** The background of a text as quads that do not overlap. Each one is the x and y of its corners: top right, top left, bottom left, bottom right. */
public final class TextBox
{
    private static final int ARC = 8;

    private TextBox()
    {}

    public static List<float[]> of(float x1, float y1, float x2, float y2, float radius)
    {
        List<float[]> out = new ArrayList<>();

        add(out, x1, y1, x2, y2, radius);

        return out;
    }

    /**
     * A box for each line that has letters.
     *
     * @param trim the space after the last letter of a line, that is not part of it
     */
    public static List<float[]> ofLines(TextLayout layout, float x, float y, float trim, float padding, float radius)
    {
        List<float[]> out = new ArrayList<>();
        float last = Float.NEGATIVE_INFINITY;

        for (TextLayout.Line line : layout.getLines())
        {
            if (line.first() == line.last())
            {
                continue;
            }

            float left = x + line.x() - padding;
            float top = Math.max(last, y + line.y() - padding);
            float bottom = y + line.y() + line.height() + padding;

            last = bottom;
            add(out, left, top, x + line.x() + Math.max(0F, line.width() - trim) + padding, bottom, radius);
        }

        return out;
    }

    private static void add(List<float[]> out, float x1, float y1, float x2, float y2, float radius)
    {
        float r = Math.max(0F, Math.min(radius, Math.min(x2 - x1, y2 - y1) / 2F));

        if (r <= 0F)
        {
            out.add(quad(x1, x2, y1, x1, x2, y2));

            return;
        }

        for (int i = 0; i < ARC; i++)
        {
            float from = inset(r, i);
            float to = inset(r, i + 1);
            float a = r * i / ARC;
            float b = r * (i + 1) / ARC;

            out.add(quad(x1 + from, x2 - from, y1 + a, x1 + to, x2 - to, y1 + b));
            out.add(quad(x1 + to, x2 - to, y2 - b, x1 + from, x2 - from, y2 - a));
        }

        if (y2 - y1 > r * 2F)
        {
            out.add(quad(x1, x2, y1 + r, x1, x2, y2 - r));
        }
    }

    /** How far the round side is from the straight one at a step of the corner. */
    private static float inset(float radius, int step)
    {
        float up = 1F - step / (float) ARC;

        return radius * (1F - (float) Math.sqrt(Math.max(0F, 1F - up * up)));
    }

    private static float[] quad(float left1, float right1, float y1, float left2, float right2, float y2)
    {
        return new float[] {right1, y1, left1, y1, left2, y2, right2, y2};
    }
}
