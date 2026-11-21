package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.mixin.client.PovRecipeBookAccessor;

import net.minecraft.client.recipebook.ClientRecipeBook;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtOps;
import net.minecraft.recipe.Ingredient;
import net.minecraft.recipe.NetworkRecipeId;
import net.minecraft.recipe.RecipeDisplayEntry;
import net.minecraft.recipe.display.RecipeDisplay;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryOps;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Optional;
import java.util.OptionalInt;

/** Stores displays using registry keys so playback can reconstruct them without the original server. */
final class PovGuiRecipeBook
{
    private static final Codec<RecipeDisplayEntry> DISPLAY = RecordCodecBuilder.create(instance -> instance.group(
        Codec.INT.xmap(NetworkRecipeId::new, NetworkRecipeId::index).fieldOf("id").forGetter(RecipeDisplayEntry::id),
        RecipeDisplay.CODEC.fieldOf("display").forGetter(RecipeDisplayEntry::display),
        Codec.INT.optionalFieldOf("group").xmap(
            value -> value.map(OptionalInt::of).orElseGet(OptionalInt::empty),
            value -> value.isPresent() ? Optional.of(value.getAsInt()) : Optional.empty()
        ).forGetter(RecipeDisplayEntry::group),
        Registries.RECIPE_BOOK_CATEGORY.getCodec().fieldOf("category").forGetter(RecipeDisplayEntry::category),
        Ingredient.CODEC.listOf().optionalFieldOf("ingredients").forGetter(RecipeDisplayEntry::craftingRequirements)
    ).apply(instance, RecipeDisplayEntry::new));

    static void capture(ClientRecipeBook book, DynamicRegistryManager registries, NbtCompound data)
    {
        RegistryOps<NbtElement> ops = registries.getOps(NbtOps.INSTANCE);
        NbtList displays = new NbtList();

        for (RecipeDisplayEntry entry : ((PovRecipeBookAccessor) book).bbs$getPovRecipes().values())
        {
            DISPLAY.encodeStart(ops, entry).result().ifPresent(displays::add);
        }

        data.put("displays", displays);
    }

    static void restore(ClientRecipeBook book, DynamicRegistryManager registries, NbtCompound data)
    {
        RegistryOps<NbtElement> ops = registries.getOps(NbtOps.INSTANCE);
        book.clear();

        for (NbtElement entry : data.getList("displays", NbtElement.COMPOUND_TYPE))
        {
            DISPLAY.parse(ops, entry).result().ifPresent(book::add);
        }

        book.refresh();
    }
}
