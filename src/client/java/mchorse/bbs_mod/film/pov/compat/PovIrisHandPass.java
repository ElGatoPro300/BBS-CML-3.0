package mchorse.bbs_mod.film.pov.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

import net.irisshaders.iris.pathways.HandRenderer;

/** Loaded only when Iris shaders are enabled. Keep each item in its designated hand pass. */
public final class PovIrisHandPass
{
    public static boolean translucent(ItemStack item)
    {
        return item.getItem() instanceof BlockItem block
            && Minecraft.getInstance().getModelManager().getBlockStateModelSet()
                .getParticleMaterial(block.getBlock().defaultBlockState()).forceTranslucent();
    }

    public static boolean accepts(ItemStack item)
    {
        return HandRenderer.getInstance().isRenderingSolid() != translucent(item);
    }

    private PovIrisHandPass()
    {}
}
