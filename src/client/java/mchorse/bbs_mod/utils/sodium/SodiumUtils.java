package mchorse.bbs_mod.utils.sodium;

import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexSodiumConsumer;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.render.VertexConsumer;

import net.caffeinemc.mods.sodium.client.SodiumClientMod;
import net.caffeinemc.mods.sodium.client.gui.SodiumGameOptions;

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
        SodiumGameOptions.PerformanceSettings options = SodiumClientMod.options().performance;
        boolean previous = options.useBlockFaceCulling;

        options.useBlockFaceCulling = enabled;

        return previous;
    }
}
