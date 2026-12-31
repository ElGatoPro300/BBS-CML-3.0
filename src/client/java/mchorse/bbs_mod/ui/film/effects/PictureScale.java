package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;

import java.util.Map;

/** How many pixels of the picture a pixel of an effect takes. */
final class PictureScale
{
    /** The height of the picture that the sizes in pixels are for. */
    private static final float HEIGHT = 1080F;

    private PictureScale()
    {}

    /** @param category the effect: it is always 1 for the clips made before their sizes followed the picture */
    static float get(Map<String, Double> values, String category, int height)
    {
        return values.getOrDefault(EffectsClip.RELATIVE_SIZE + category, 0D) > 0D ? height / HEIGHT : 1F;
    }
}
