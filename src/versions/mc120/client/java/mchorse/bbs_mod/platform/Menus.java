package mchorse.bbs_mod.platform;

import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.HorseInventoryScreen;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.animal.equine.AbstractChestedHorse;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.HorseInventoryMenu;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** What the screens of the game keep, in the way of each version. */
public final class Menus
{
    private Menus()
    {}

    public static void writeOffers(CompoundTag data, MerchantOffers offers, HolderLookup.Provider registries)
    {
        data.put("offers", offers.createTag());
    }

    public static MerchantOffers readOffers(CompoundTag data, HolderLookup.Provider registries)
    {
        return data.contains("offers", Tag.TAG_COMPOUND) ? new MerchantOffers(data.getCompound("offers")) : new MerchantOffers();
    }

    public static void writeEffects(CompoundTag data, Collection<MobEffectInstance> effects, HolderLookup.Provider registries)
    {
        ListTag list = new ListTag();

        for (MobEffectInstance effect : effects)
        {
            list.add(effect.save(new CompoundTag()));
        }

        data.put("values", list);
    }

    public static List<MobEffectInstance> readEffects(CompoundTag data, HolderLookup.Provider registries)
    {
        List<MobEffectInstance> effects = new ArrayList<>();
        ListTag list = data.getList("values", Tag.TAG_COMPOUND);

        for (int i = 0; i < list.size(); i++)
        {
            MobEffectInstance effect = MobEffectInstance.load(list.getCompound(i));

            if (effect != null)
            {
                effects.add(effect);
            }
        }

        return effects;
    }

    public static List<Component> pages(BookViewScreen.BookAccess book)
    {
        List<Component> pages = new ArrayList<>();

        for (int i = 0; i < book.getPageCount(); i++)
        {
            FormattedText page = book.getPage(i);

            pages.add(page instanceof Component text ? text : Component.literal(page.getString()));
        }

        return pages;
    }

    public static BookViewScreen.BookAccess book(List<Component> pages)
    {
        return new BookViewScreen.BookAccess()
        {
            @Override
            public int getPageCount()
            {
                return pages.size();
            }

            @Override
            public FormattedText getPageRaw(int index)
            {
                return pages.get(index);
            }
        };
    }

    /** How many columns of slots the chest of a mount has. */
    public static int mountColumns(HorseInventoryScreen screen, AbstractHorse mount)
    {
        return mount instanceof AbstractChestedHorse chested && chested.hasChest() ? chested.getInventoryColumns() : 0;
    }

    public static HorseInventoryMenu mountMenu(Inventory inventory, Container storage, AbstractHorse mount, int columns)
    {
        return new HorseInventoryMenu(0, inventory, storage, mount);
    }

    public static HorseInventoryScreen mountScreen(HorseInventoryMenu menu, Inventory inventory, AbstractHorse mount, int columns)
    {
        return new HorseInventoryScreen(menu, inventory, mount);
    }
}
