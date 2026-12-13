package mchorse.bbs_mod.forms.renderers.utils;

import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.render.LightmapTextureManager;

/** Packing of the fixed light level of a form into Minecraft light map coordinates. */
public final class FormLightingRender
{
    private FormLightingRender()
    {}

    /**
     * Absolute light for a fixed level. Whole levels use the discrete Minecraft levels 0 to 15; otherwise the level is
     * mapped through the same continuous light map range as the blend, so 7.5 is not snapped to a whole level.
     */
    public static int packFixedLevel(float level, boolean truncate)
    {
        float clamped = MathUtils.clamp(level, 0F, 15F);

        if (truncate)
        {
            int whole = Math.round(clamped);

            return LightmapTextureManager.pack(whole, whole);
        }

        int coordinate = Math.round(Lerps.lerp(0F, (float) LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE, clamped / 15F));

        return coordinate | coordinate << 16;
    }
}
