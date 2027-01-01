package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.mixin.client.PovRecipeBookAccessor;

import net.minecraft.client.ClientRecipeBook;
import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.util.Set;

/** Keeps which recipes the player knew, by their ids. */
final class PovGuiRecipeBook
{
    private PovGuiRecipeBook()
    {}

    static void capture(ClientRecipeBook book, RegistryAccess registries, CompoundTag data)
    {
        ListTag known = new ListTag();

        for (ResourceLocation id : ((PovRecipeBookAccessor) book).bbs$getPovKnownRecipes())
        {
            known.add(StringTag.valueOf(id.toString()));
        }

        data.put("known", known);
    }

    static void restore(ClientRecipeBook book, RegistryAccess registries, CompoundTag data)
    {
        Set<ResourceLocation> known = ((PovRecipeBookAccessor) book).bbs$getPovKnownRecipes();

        known.clear();

        for (Tag entry : data.getList("known", Tag.TAG_STRING))
        {
            ResourceLocation id = ResourceLocation.tryParse(entry.getAsString());

            if (id != null)
            {
                known.add(id);
            }
        }

        book.setupCollections(Minecraft.getInstance().getConnection().getRecipeManager().getRecipes(), registries);
    }
}
