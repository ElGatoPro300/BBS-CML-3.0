package mchorse.bbs_mod.mixin.client;

import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.client.toast.RecipeToast$DisplayItems")
public interface PovRecipeToastItemAccessor
{
    @Accessor("unlockedItem")
    ItemStack bbs$getPovUnlockedItem();
}
