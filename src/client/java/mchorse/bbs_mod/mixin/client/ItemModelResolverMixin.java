package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.renderer.item.ItemDisplayContextTracker;

import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemModelResolver.class)
public class ItemModelResolverMixin
{
    @Inject(
        method = "updateForTopItem",
        at = @At("HEAD")
    )
    private void bbs$trackDisplayContext(ItemStackRenderState state, ItemStack stack, ItemDisplayContext mode, Level world, ItemOwner held, int seed, CallbackInfo info)
    {
        ItemDisplayContextTracker.set(mode);
    }
}
