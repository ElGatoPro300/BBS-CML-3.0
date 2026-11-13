package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.toast.RecipeToast;
import net.minecraft.recipe.RecipeEntry;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(RecipeToast.class)
public interface PovRecipeToastAccessor
{
    @Accessor("recipes")
    List<RecipeEntry<?>> bbs$getPovRecipes();
}
