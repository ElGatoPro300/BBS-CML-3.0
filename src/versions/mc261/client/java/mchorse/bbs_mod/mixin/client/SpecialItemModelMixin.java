package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.render.FormItemBounds;
import mchorse.bbs_mod.client.renderer.item.ItemDisplayContextTracker;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.SpecialModelWrapper;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import org.joml.Vector3fc;

@Mixin(SpecialModelWrapper.class)
public class SpecialItemModelMixin
{
    @Redirect(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState$LayerRenderState;setupSpecialModel(Lnet/minecraft/client/renderer/special/SpecialModelRenderer;Ljava/lang/Object;)V"))
    private <T> void bbs$configureFormItem(ItemStackRenderState.LayerRenderState layer, SpecialModelRenderer<T> renderer, T data,
        ItemStackRenderState state, ItemStack stack, ItemModelResolver resolver, ItemDisplayContext mode, ClientLevel world, ItemOwner held, int seed)
    {
        layer.setupSpecialModel(renderer, data);
        ItemDisplayContextTracker.set(mode);

        if (mode == ItemDisplayContext.GUI)
        {
            Vector3fc[] bounds = FormItemBounds.collect(data, mode);
            if (bounds != null)
            {
                layer.setExtents(() -> bounds);
                state.setAnimated();
                state.setOversizedInGui(true);
            }
        }
    }
}
