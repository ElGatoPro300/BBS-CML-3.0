package mchorse.bbs_mod.mixin.client;

import net.minecraft.stats.RecipeBook;
import net.minecraft.stats.RecipeBookSettings;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RecipeBook.class)
public interface PovRecipeBookAccessor
{
    @Accessor("bookSettings")
    RecipeBookSettings bbs$getOptions();
}
