package mchorse.bbs_mod.film.pov.compat;

import net.minecraft.world.item.ItemStack;

import net.irisshaders.iris.pathways.HandRenderer;

/** Loaded only when Iris shaders are enabled. Keep each item in its designated hand pass. */
public final class PovIrisHandPass
{
    /** Whether an item is drawn in the pass in progress. Iris leaves the hands of the other one out by the same answer, any other would lose the item in both. */
    public static boolean accepts(ItemStack item)
    {
        HandRenderer renderer = HandRenderer.getInstance();

        return renderer.isRenderingSolid() != renderer.isHandTranslucent(item);
    }

    private PovIrisHandPass()
    {}
}
