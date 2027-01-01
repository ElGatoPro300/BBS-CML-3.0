package mchorse.bbs_mod.film.pov.compat;

import mchorse.bbs_mod.platform.GameLayers;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

import net.irisshaders.iris.pathways.HandRenderer;

/** Loaded only when Iris shaders are enabled. Keep each item in its designated hand pass. */
public final class PovIrisHandPass
{
    public static boolean translucent(ItemStack item)
    {
        return item.getItem() instanceof BlockItem block
            && GameLayers.isTranslucent(block.getBlock().defaultBlockState());
    }

    public static boolean accepts(ItemStack item)
    {
        return HandRenderer.INSTANCE.isRenderingSolid() != translucent(item);
    }

    private PovIrisHandPass()
    {}
}
