package mchorse.bbs_mod.platform;

import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SkullBlock;

/** The heads that are worn. */
public final class Skulls
{
    private Skulls()
    {}

    /** The layer of a head, with the skin of whom the stack is of. */
    public static RenderType layer(SkullBlock.Type type, ItemStack stack)
    {
        return SkullBlockRenderer.getRenderType(type, stack.get(DataComponents.PROFILE));
    }
}
