package mchorse.bbs_mod.film.pov.compat;

import net.minecraft.client.render.BlockRenderLayer;
import net.minecraft.client.render.BlockRenderLayers;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;

import net.irisshaders.iris.pathways.HandRenderer;

/** Loaded only when Iris shaders are enabled. Keep each item in its designated hand pass. */
public final class PovIrisHandPass
{
    public static boolean translucent(ItemStack item)
    {
        return item.getItem() instanceof BlockItem block
            && BlockRenderLayers.getBlockLayer(block.getBlock().getDefaultState()) == BlockRenderLayer.TRANSLUCENT;
    }

    public static boolean accepts(ItemStack item)
    {
        return HandRenderer.INSTANCE.isRenderingSolid() != translucent(item);
    }

    private PovIrisHandPass()
    {}
}
