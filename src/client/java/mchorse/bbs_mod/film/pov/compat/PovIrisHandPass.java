package mchorse.bbs_mod.film.pov.compat;

import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

import net.irisshaders.iris.pathways.HandRenderer;

/** Loaded only when Iris shaders are enabled. Keep each item in its designated hand pass. */
public final class PovIrisHandPass
{
    public static boolean translucent(ItemStack item)
    {
        return item.getItem() instanceof BlockItem block
            && ItemBlockRenderTypes.getChunkRenderType(block.getBlock().defaultBlockState()) == RenderType.translucent();
    }

    public static boolean accepts(ItemStack item)
    {
        return HandRenderer.INSTANCE.isRenderingSolid() != translucent(item);
    }

    private PovIrisHandPass()
    {}
}
