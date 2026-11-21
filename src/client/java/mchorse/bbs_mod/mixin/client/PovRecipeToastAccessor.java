package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.toast.RecipeToast;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(RecipeToast.class)
public interface PovRecipeToastAccessor
{
    @Accessor("displayItems")
    List<?> bbs$getPovDisplayItems();

    @Accessor("currentItemsDisplayed")
    int bbs$getPovDisplayIndex();
}
