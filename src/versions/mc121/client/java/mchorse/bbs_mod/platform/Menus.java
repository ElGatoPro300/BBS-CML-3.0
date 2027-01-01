package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.mixin.client.PovHorseScreenAccessor;

import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.HorseInventoryScreen;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.HorseInventoryMenu;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.Collection;
import java.util.List;

/** What the screens of the game keep, in the way of each version. */
public final class Menus
{
    private Menus()
    {}

    public static void writeOffers(CompoundTag data, MerchantOffers offers, HolderLookup.Provider registries)
    {
        data.put("offers", MerchantOffers.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), offers).getOrThrow());
    }

    public static MerchantOffers readOffers(CompoundTag data, HolderLookup.Provider registries)
    {
        return MerchantOffers.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), data.getCompound("offers")).result().orElseGet(MerchantOffers::new);
    }

    public static void writeEffects(CompoundTag data, Collection<MobEffectInstance> effects, HolderLookup.Provider registries)
    {
        data.put("values", MobEffectInstance.CODEC.listOf().encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), List.copyOf(effects)).getOrThrow());
    }

    public static List<MobEffectInstance> readEffects(CompoundTag data, HolderLookup.Provider registries)
    {
        return data.contains("values")
            ? MobEffectInstance.CODEC.listOf().parse(registries.createSerializationContext(NbtOps.INSTANCE), data.get("values")).result().orElseGet(List::of)
            : List.of();
    }

    public static List<Component> pages(BookViewScreen.BookAccess book)
    {
        return book.pages();
    }

    public static BookViewScreen.BookAccess book(List<Component> pages)
    {
        return new BookViewScreen.BookAccess(pages);
    }

    /** How many columns of slots the chest of a mount has. */
    public static int mountColumns(HorseInventoryScreen screen, AbstractHorse mount)
    {
        return ((PovHorseScreenAccessor) screen).bbs$getPovHorseColumns();
    }

    public static HorseInventoryMenu mountMenu(Inventory inventory, Container storage, AbstractHorse mount, int columns)
    {
        return new HorseInventoryMenu(0, inventory, storage, mount, columns);
    }

    public static HorseInventoryScreen mountScreen(HorseInventoryMenu menu, Inventory inventory, AbstractHorse mount, int columns)
    {
        return new HorseInventoryScreen(menu, inventory, mount, columns);
    }
}
