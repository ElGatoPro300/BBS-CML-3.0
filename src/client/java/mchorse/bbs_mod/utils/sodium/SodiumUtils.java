package mchorse.bbs_mod.utils.sodium;

import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexSodiumConsumer;
import mchorse.bbs_mod.platform.SodiumOptions;
import mchorse.bbs_mod.utils.colors.Color;

import com.mojang.blaze3d.vertex.VertexConsumer;

public class SodiumUtils
{
    public static VertexConsumer createVertexBuffer(VertexConsumer b, Color color)
    {
        return new RecolorVertexSodiumConsumer(b, color);
    }

    /**
     * Whether the sides of the blocks that face away from the place of the camera are left out.
     *
     * @return how it was
     */
    public static boolean setBlockFaceCulling(boolean enabled)
    {
        return SodiumOptions.setBlockFaceCulling(enabled);
    }
}
