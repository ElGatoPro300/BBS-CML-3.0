package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.mixin.client.PovCreativeScreenAccessor;
import mchorse.bbs_mod.mixin.client.PovMerchantScreenAccessor;
import mchorse.bbs_mod.mixin.client.PovTextFieldAccessor;
import mchorse.bbs_mod.platform.EnchantingBooks;
import mchorse.bbs_mod.platform.GameClient;
import mchorse.bbs_mod.platform.GameRegistries;
import mchorse.bbs_mod.platform.Menus;
import mchorse.bbs_mod.platform.RecipeBooks;
import mchorse.bbs_mod.platform.ScreenTicks;
import mchorse.bbs_mod.platform.Tags;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.client.gui.screens.inventory.HorseInventoryScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Native codecs preserve recipe/merchant components; opaque metadata is not exposed as raw JSON in the UI. */
public final class PovGuiMetadata
{
    public static String capture(Minecraft client, Screen screen)
    {
        CompoundTag data = new CompoundTag();
        CompoundTag recipes = RecipeBooks.write(client.player.getRecipeBook().getBookSettings());
        PovGuiRecipeBook.capture(client.player.getRecipeBook(), client.level.registryAccess(), recipes);
        data.put("recipes", recipes);
        ListTag fields = new ListTag();
        for (EditBox field : fields(screen))
        {
            CompoundTag entry = new CompoundTag();
            entry.putString("text", field.getValue());
            entry.putInt("cursor", field.getCursorPosition());
            entry.putInt("selection", ((PovTextFieldAccessor) field).bbs$getPovSelectionEnd());
            entry.putBoolean("focused", field.isFocused());
            fields.add(entry);
        }
        data.put("fields", fields);
        if (screen instanceof CreativeModeInventoryScreen creative)
        {
            PovCreativeScreenAccessor source = (PovCreativeScreenAccessor) creative;
            data.putString("tab", BuiltInRegistries.CREATIVE_MODE_TAB.getKey(PovCreativeScreenAccessor.bbs$getPovTab()).toString());
            data.putFloat("scroll", source.bbs$getPovScroll());
            data.putBoolean("operator_tab", source.bbs$hasPovOperatorTab());
            data.putInt("entries", creative.getMenu().items.size());
        }
        if (screen instanceof MerchantScreen merchant)
        {
            MerchantMenu handler = merchant.getMenu();
            Menus.writeOffers(data, handler.getOffers(), client.level.registryAccess());
            data.putInt("experience", handler.getTraderXp());
            data.putInt("merchant_level", handler.getTraderLevel());
            data.putBoolean("leveled", handler.showProgressBar());
            data.putBoolean("refresh", handler.canRestock());
            data.putInt("trade", ((PovMerchantScreenAccessor) merchant).bbs$getPovTrade());
            data.putInt("trade_scroll", ((PovMerchantScreenAccessor) merchant).bbs$getPovTradeScroll());
        }
        PovGuiMountAdapter.capture(screen, data);
        return data.toString();
    }

    public static CompoundTag decode(String text)
    {
        try
        {
            return text.isEmpty() ? new CompoundTag() : Tags.parse(text);
        }
        catch (Exception ignored)
        {
            return new CompoundTag();
        }
    }

    public static void prepare(PovGuiPlayer player, CompoundTag data)
    {
        Minecraft client = Minecraft.getInstance();
        CompoundTag recipes = Tags.getCompound(data, "recipes");
        PovGuiRecipeBook.restore(player.getRecipeBook(), client.level.registryAccess(), recipes);
        player.getRecipeBook().setBookSettings(RecipeBooks.read(recipes));
    }

    public static void apply(Screen screen, CompoundTag data)
    {
        Minecraft client = Minecraft.getInstance();
        if (screen instanceof CreativeModeInventoryScreen creative)
        {
            PovCreativeScreenAccessor target = (PovCreativeScreenAccessor) creative;
            Identifier id = Identifier.tryParse(Tags.getString(data, "tab"));
            CreativeModeTab tab = id == null ? null : GameRegistries.value(BuiltInRegistries.CREATIVE_MODE_TAB, id);
            if (tab != null)
            {
                target.bbs$selectPovTab(tab);
            }
            target.bbs$setPovScroll(Tags.getFloat(data, "scroll"));
            creative.getMenu().items.clear();
            for (int i = 0; i < Math.min(20000, Tags.getInt(data, "entries")); i++)
            {
                creative.getMenu().items.add(ItemStack.EMPTY);
            }
        }
        if (screen instanceof MerchantScreen merchant)
        {
            MerchantMenu handler = merchant.getMenu();
            handler.setOffers(Menus.readOffers(data, client.level.registryAccess()));
            handler.setXp(Tags.getInt(data, "experience"));
            handler.setMerchantLevel(Tags.getInt(data, "merchant_level"));
            handler.setShowProgressBar(Tags.getBoolean(data, "leveled"));
            handler.setCanRestock(Tags.getBoolean(data, "refresh"));
            int index = Tags.getInt(data, "trade");
            handler.setSelectionHint(index);
            ((PovMerchantScreenAccessor) merchant).bbs$setPovTrade(index);
            ((PovMerchantScreenAccessor) merchant).bbs$setPovTradeScroll(Tags.getInt(data, "trade_scroll"));
        }
        applyFields(screen, data);
    }

    public static void applyFields(Screen screen, CompoundTag data)
    {
        List<EditBox> fields = fields(screen);
        ListTag entries = Tags.getList(data, "fields", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(fields.size(), entries.size()); i++)
        {
            EditBox field = fields.get(i);
            CompoundTag entry = Tags.getCompound(entries, i);
            if (!field.getValue().equals(Tags.getString(entry, "text")))
            {
                field.setValue(Tags.getString(entry, "text"));
            }
            GameClient.moveCursor(field, Tags.getInt(entry, "cursor"));
            field.setHighlightPos(Tags.getInt(entry, "selection"));
            field.setFocused(Tags.getBoolean(entry, "focused"));
        }
    }

    public static void selectTab(CompoundTag data)
    {
        Identifier id = Identifier.tryParse(Tags.getString(data, "tab"));
        CreativeModeTab tab = id == null ? null : GameRegistries.value(BuiltInRegistries.CREATIVE_MODE_TAB, id);
        if (tab != null)
        {
            PovCreativeScreenAccessor.bbs$setPovTab(tab);
        }
    }

    public static String captureEffects(Minecraft client)
    {
        CompoundTag data = new CompoundTag();
        Menus.writeEffects(data, client.player.getActiveEffects(), client.level.registryAccess());
        return data.toString();
    }

    public static String captureAnimation(Screen screen)
    {
        CompoundTag data = new CompoundTag();
        if (screen instanceof HorseInventoryScreen)
        {
            data.putInt("ticks", ScreenTicks.mount(screen).tickCount);
        }
        if (screen instanceof EnchantmentScreen book)
        {
            data.putInt("ticks", EnchantingBooks.ticks(book));
            data.putFloat("next_page_angle", book.flip);
            data.putFloat("page_angle", book.oFlip);
            data.putFloat("approximate_page_angle", book.flipT);
            data.putFloat("page_rotation_speed", book.flipA);
            data.putFloat("next_page_turning_speed", book.open);
            data.putFloat("page_turning_speed", book.oOpen);
        }
        else if (screen instanceof BookEditScreen editor)
        {
            data.putInt("ticks", ScreenTicks.book(editor));
        }
        return data.toString();
    }

    public static void applyAnimation(Screen screen, String text)
    {
        if (screen instanceof HorseInventoryScreen)
        {
            ScreenTicks.mount(screen).tickCount = Tags.getInt(decode(text), "ticks");
        }
        if (screen instanceof EnchantmentScreen book)
        {
            CompoundTag data = decode(text);
            EnchantingBooks.ticks(book, Tags.getInt(data, "ticks"));
            book.flip = Tags.getFloat(data, "next_page_angle");
            book.oFlip = Tags.getFloat(data, "page_angle");
            book.flipT = Tags.getFloat(data, "approximate_page_angle");
            book.flipA = Tags.getFloat(data, "page_rotation_speed");
            book.open = Tags.getFloat(data, "next_page_turning_speed");
            book.oOpen = Tags.getFloat(data, "page_turning_speed");
        }
        else if (screen instanceof BookEditScreen editor)
        {
            ScreenTicks.book(editor, Tags.getInt(decode(text), "ticks"));
        }
    }

    public static void applyEffects(PovGuiPlayer player, String text)
    {
        CompoundTag data = decode(text);
        player.setEffects(Menus.readEffects(data, player.level().registryAccess()));
    }

    private static List<EditBox> fields(ContainerEventHandler parent)
    {
        List<EditBox> result = new ArrayList<>();
        collect(parent, result);
        return result;
    }

    private static void collect(ContainerEventHandler parent, List<EditBox> result)
    {
        for (GuiEventListener element : parent.children())
        {
            if (element instanceof EditBox field)
            {
                result.add(field);
            }
            else if (element instanceof ContainerEventHandler child)
            {
                collect(child, result);
            }
        }
    }

    private PovGuiMetadata()
    {}
}
