package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.mixin.client.PovRecipeBookAccessor;

import net.minecraft.client.ClientRecipeBook;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.item.crafting.display.RecipeDisplayId;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Optional;
import java.util.OptionalInt;

/** Stores displays using registry keys so playback can reconstruct them without the original server. */
final class PovGuiRecipeBook
{
    private static final Codec<RecipeDisplayEntry> DISPLAY = RecordCodecBuilder.create(instance -> instance.group(
        Codec.INT.xmap(RecipeDisplayId::new, RecipeDisplayId::index).fieldOf("id").forGetter(RecipeDisplayEntry::id),
        RecipeDisplay.CODEC.fieldOf("display").forGetter(RecipeDisplayEntry::display),
        Codec.INT.optionalFieldOf("group").xmap(
            value -> value.map(OptionalInt::of).orElseGet(OptionalInt::empty),
            value -> value.isPresent() ? Optional.of(value.getAsInt()) : Optional.empty()
        ).forGetter(RecipeDisplayEntry::group),
        BuiltInRegistries.RECIPE_BOOK_CATEGORY.byNameCodec().fieldOf("category").forGetter(RecipeDisplayEntry::category),
        Ingredient.CODEC.listOf().optionalFieldOf("ingredients").forGetter(RecipeDisplayEntry::craftingRequirements)
    ).apply(instance, RecipeDisplayEntry::new));

    static void capture(ClientRecipeBook book, RegistryAccess registries, CompoundTag data)
    {
        RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
        ListTag displays = new ListTag();

        for (RecipeDisplayEntry entry : ((PovRecipeBookAccessor) book).bbs$getPovRecipes().values())
        {
            DISPLAY.encodeStart(ops, entry).result().ifPresent(displays::add);
        }

        data.put("displays", displays);
    }

    static void restore(ClientRecipeBook book, RegistryAccess registries, CompoundTag data)
    {
        RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
        book.clear();

        for (Tag entry : data.getList("displays").orElseGet(ListTag::new))
        {
            DISPLAY.parse(ops, entry).result().ifPresent(book::add);
        }

        book.rebuildCollections();
    }
}
