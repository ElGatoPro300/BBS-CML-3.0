package mchorse.bbs_mod.platform;

import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

import com.mojang.blaze3d.vertex.PoseStack;

/** Draws an item that the mod draws by itself. */
public abstract class PlatformItemRenderer<T> implements BuiltinItemRendererRegistry.DynamicItemRenderer
{
    /** @param id the name the models of the items give to the renderer, in the versions where they choose it */
    public static void register(ItemLike item, String id, PlatformItemRenderer<?> renderer)
    {
        BuiltinItemRendererRegistry.INSTANCE.register(item, renderer);
    }

    /** @return what is drawn for a stack, or {@code null} */
    protected abstract T find(ItemStack stack);

    protected abstract void draw(T item, ItemDisplayContext mode, PoseStack matrices, MultiBufferSource consumers, int light, int overlay);

    @Override
    public void render(ItemStack stack, ItemDisplayContext mode, PoseStack matrices, MultiBufferSource consumers, int light, int overlay)
    {
        T item = this.find(stack);

        if (item != null)
        {
            this.draw(item, mode, matrices, consumers, light, overlay);
        }
    }
}
