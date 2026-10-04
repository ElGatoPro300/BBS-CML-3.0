package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.render.FormItemBounds;

import net.minecraft.client.item.ItemModelManager;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.item.model.SpecialItemModel;
import net.minecraft.client.render.item.model.special.SpecialModelRenderer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.HeldItemContext;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import org.joml.Vector3fc;

@Mixin(SpecialItemModel.class)
public class SpecialItemModelMixin
{
    @Redirect(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/item/ItemRenderState$LayerRenderState;setSpecialModel(Lnet/minecraft/client/render/item/model/special/SpecialModelRenderer;Ljava/lang/Object;)V"))
    private <T> void bbs$configureFormItem(ItemRenderState.LayerRenderState layer, SpecialModelRenderer<T> renderer, T data,
        ItemRenderState state, ItemStack stack, ItemModelManager resolver, ItemDisplayContext mode, ClientWorld world, HeldItemContext held, int seed)
    {
        layer.setSpecialModel(renderer, data);
        if (mode == ItemDisplayContext.GUI)
        {
            Vector3fc[] bounds = FormItemBounds.collect(data, mode);
            if (bounds != null)
            {
                layer.setVertices(() -> bounds);
                state.markAnimated();
                state.setOversizedInGui(true);
            }
        }
    }
}
