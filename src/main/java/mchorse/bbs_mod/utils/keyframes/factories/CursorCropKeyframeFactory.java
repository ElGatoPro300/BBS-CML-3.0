package mchorse.bbs_mod.utils.keyframes.factories;

import org.joml.Vector4f;

/** Pixel margins use native vector interpolation with a crop-specific client inspector. */
public final class CursorCropKeyframeFactory extends Vector4fKeyframeFactory
{
    @Override
    public Vector4f createEmpty()
    {
        return new Vector4f(0F);
    }
}
