package mchorse.bbs_mod.text.style;

import mchorse.bbs_mod.utils.colors.Color;

import java.util.ArrayList;
import java.util.List;

/**
 * A shape of the letters that is behind them: a stroke or a shadow. In pixels of the font.
 *
 * @param grow how much wider than the letters it is to each side
 */
public record TextLayer(float x, float y, float grow, float blur, Color color, boolean shadow)
{
    /** The layers of a style from the one at the back to the one in front. Each stroke is around the one before it, and the shadows are of all of them. */
    public static List<TextLayer> of(TextStyle style)
    {
        List<TextLayer> strokes = new ArrayList<>();
        float grow = 0F;

        for (TextStyleFields.Stroke stroke : TextStyleFields.STROKES)
        {
            float width = style.get(stroke.width());
            Color color = style.get(stroke.color());

            if (width > 0F && color.a > 0F)
            {
                grow += width;
                strokes.add(0, new TextLayer(0F, 0F, grow, 0F, color, false));
            }
        }

        List<TextLayer> out = new ArrayList<>();

        for (int i = TextStyleFields.SHADOWS.size() - 1; i >= 0; i--)
        {
            TextStyleFields.Shadow shadow = TextStyleFields.SHADOWS.get(i);
            Color color = style.get(shadow.color());

            if (color.a > 0F)
            {
                out.add(new TextLayer(style.get(shadow.x()), style.get(shadow.y()), grow + style.get(shadow.spread()), style.get(shadow.blur()), color, true));
            }
        }

        out.addAll(strokes);

        return out;
    }

    /** How far from the letters it gets. */
    public float reach()
    {
        return this.grow + this.blur + Math.max(Math.abs(this.x), Math.abs(this.y));
    }
}
