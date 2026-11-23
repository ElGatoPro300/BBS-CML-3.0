package mchorse.bbs_mod.film.pov.compat;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;

import net.irisshaders.iris.pathways.HandRenderer;

/** Loaded only when Iris shaders are enabled. Keep each item in its designated hand pass. */
public final class PovIrisHandPass
{
    public static boolean translucent(ItemStack item)
    {
        return item.getItem() instanceof BlockItem block
            && RenderLayers.getBlockLayer(block.getBlock().getDefaultState()) == RenderLayer.getTranslucent();
    }

    public static boolean accepts(ItemStack item)
    {
        return HandRenderer.INSTANCE.isRenderingSolid() != translucent(item);
    }

    private PovIrisHandPass()
    {}
}
