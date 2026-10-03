package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.colors.Color;

import java.util.Map;

public class ColorTintPass
{
    public void render(Batcher2D batcher, int width, int height, Map<String, Double> values, Map<String, Integer> colorValues)
    {
        Integer tint = colorValues != null ? colorValues.get(EffectsClip.COLOR_TINT) : null;
        Double opacity = values != null ? values.get(EffectsClip.COLOR_OPACITY) : null;

        if (tint == null && opacity == null)
        {
            return;
        }

        int baseColor = tint != null ? tint : 0xFFFFFFFF;
        float alphaFactor = opacity != null ? (float) Math.max(0D, Math.min(1D, opacity)) : 1F;

        Color color = new Color().set(baseColor);

        color.a *= alphaFactor;

        if (color.a > 0.001F)
        {
            batcher.box(0, 0, width, height, color.getARGBColor());
        }
    }
}
