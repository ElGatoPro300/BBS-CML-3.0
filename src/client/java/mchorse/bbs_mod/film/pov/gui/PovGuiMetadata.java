package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.mixin.client.PovBookEditAccessor;
import mchorse.bbs_mod.mixin.client.PovCreativeScreenAccessor;
import mchorse.bbs_mod.mixin.client.PovHorseScreenAccessor;
import mchorse.bbs_mod.mixin.client.PovMerchantScreenAccessor;
import mchorse.bbs_mod.mixin.client.PovRecipeBookAccessor;
import mchorse.bbs_mod.mixin.client.PovTextFieldAccessor;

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
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.stats.RecipeBookSettings;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Native codecs preserve recipe/merchant components; opaque metadata is not exposed as raw JSON in the UI. */
public final class PovGuiMetadata
{
    public static String capture(Minecraft client, Screen screen)
    {
        CompoundTag data = new CompoundTag();
        CompoundTag recipes = new CompoundTag();
        client.player.getRecipeBook().getBookSettings().write(recipes);
        ListTag known = new ListTag();
        for (ResourceLocation id : ((PovRecipeBookAccessor) client.player.getRecipeBook()).bbs$getPovKnownRecipes())
        {
            known.add(StringTag.valueOf(id.toString()));
        }
        recipes.put("known", known);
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
            data.put("offers", handler.getOffers().createTag());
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
            return text.isEmpty() ? new CompoundTag() : TagParser.parseTag(text);
        }
        catch (Exception ignored)
        {
            return new CompoundTag();
        }
    }

    public static void prepare(PovGuiPlayer player, CompoundTag data)
    {
        Minecraft client = Minecraft.getInstance();
        CompoundTag recipes = data.getCompound("recipes");
        player.getRecipeBook().setBookSettings(RecipeBookSettings.read(recipes));
        Set<ResourceLocation> known = ((PovRecipeBookAccessor) player.getRecipeBook()).bbs$getPovKnownRecipes();
        known.clear();
        for (Tag entry : recipes.getList("known", Tag.TAG_STRING))
        {
            ResourceLocation id = ResourceLocation.tryParse(entry.getAsString());
            if (id != null)
            {
                known.add(id);
            }
        }
        player.getRecipeBook().setupCollections(client.getConnection().getRecipeManager().getRecipes(), client.level.registryAccess());
    }

    public static void apply(Screen screen, CompoundTag data)
    {
        Minecraft client = Minecraft.getInstance();
        if (screen instanceof CreativeModeInventoryScreen creative)
        {
            PovCreativeScreenAccessor target = (PovCreativeScreenAccessor) creative;
            ResourceLocation id = ResourceLocation.tryParse(data.getString("tab"));
            CreativeModeTab tab = id == null ? null : BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
            if (tab != null)
            {
                target.bbs$selectPovTab(tab);
            }
            target.bbs$setPovScroll(data.getFloat("scroll"));
            creative.getMenu().items.clear();
            for (int i = 0; i < Math.min(20000, data.getInt("entries")); i++)
            {
                creative.getMenu().items.add(ItemStack.EMPTY);
            }
        }
        if (screen instanceof MerchantScreen merchant)
        {
            MerchantMenu handler = merchant.getMenu();
            handler.setOffers(data.contains("offers", Tag.TAG_COMPOUND)
                ? new MerchantOffers(data.getCompound("offers")) : new MerchantOffers());
            handler.setXp(data.getInt("experience"));
            handler.setMerchantLevel(data.getInt("merchant_level"));
            handler.setShowProgressBar(data.getBoolean("leveled"));
            handler.setCanRestock(data.getBoolean("refresh"));
            int index = data.getInt("trade");
            handler.setSelectionHint(index);
            ((PovMerchantScreenAccessor) merchant).bbs$setPovTrade(index);
            ((PovMerchantScreenAccessor) merchant).bbs$setPovTradeScroll(data.getInt("trade_scroll"));
        }
        applyFields(screen, data);
    }

    public static void applyFields(Screen screen, CompoundTag data)
    {
        List<EditBox> fields = fields(screen);
        ListTag entries = data.getList("fields", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(fields.size(), entries.size()); i++)
        {
            EditBox field = fields.get(i);
            CompoundTag entry = entries.getCompound(i);
            if (!field.getValue().equals(entry.getString("text")))
            {
                field.setValue(entry.getString("text"));
            }
            field.moveCursorTo(entry.getInt("cursor"), false);
            field.setHighlightPos(entry.getInt("selection"));
            field.setFocused(entry.getBoolean("focused"));
        }
    }

    public static void selectTab(CompoundTag data)
    {
        ResourceLocation id = ResourceLocation.tryParse(data.getString("tab"));
        CreativeModeTab tab = id == null ? null : BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
        if (tab != null)
        {
            PovCreativeScreenAccessor.bbs$setPovTab(tab);
        }
    }

    public static String captureEffects(Minecraft client)
    {
        CompoundTag data = new CompoundTag();
        ListTag list = new ListTag();
        for (MobEffectInstance effect : client.player.getActiveEffects())
        {
            list.add(effect.save(new CompoundTag()));
        }
        data.put("values", list);
        return data.toString();
    }

    public static String captureAnimation(Screen screen)
    {
        CompoundTag data = new CompoundTag();
        if (screen instanceof HorseInventoryScreen)
        {
            data.putInt("ticks", ((PovHorseScreenAccessor) screen).bbs$getPovHorse().tickCount);
        }
        if (screen instanceof EnchantmentScreen book)
        {
            data.putInt("ticks", book.time);
            data.putFloat("next_page_angle", book.flip);
            data.putFloat("page_angle", book.oFlip);
            data.putFloat("approximate_page_angle", book.flipT);
            data.putFloat("page_rotation_speed", book.flipA);
            data.putFloat("next_page_turning_speed", book.open);
            data.putFloat("page_turning_speed", book.oOpen);
        }
        else if (screen instanceof BookEditScreen editor)
        {
            data.putInt("ticks", ((PovBookEditAccessor) editor).bbs$getPovBookTicks());
        }
        return data.toString();
    }

    public static void applyAnimation(Screen screen, String text)
    {
        if (screen instanceof HorseInventoryScreen)
        {
            ((PovHorseScreenAccessor) screen).bbs$getPovHorse().tickCount = decode(text).getInt("ticks");
        }
        if (screen instanceof EnchantmentScreen book)
        {
            CompoundTag data = decode(text);
            book.time = data.getInt("ticks");
            book.flip = data.getFloat("next_page_angle");
            book.oFlip = data.getFloat("page_angle");
            book.flipT = data.getFloat("approximate_page_angle");
            book.flipA = data.getFloat("page_rotation_speed");
            book.open = data.getFloat("next_page_turning_speed");
            book.oOpen = data.getFloat("page_turning_speed");
        }
        else if (screen instanceof BookEditScreen editor)
        {
            ((PovBookEditAccessor) editor).bbs$setPovBookTicks(decode(text).getInt("ticks"));
        }
    }

    public static void applyEffects(PovGuiPlayer player, String text)
    {
        CompoundTag data = decode(text);
        List<MobEffectInstance> effects = new ArrayList<>();
        if (data.contains("values", Tag.TAG_LIST))
        {
            ListTag list = data.getList("values", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++)
            {
                MobEffectInstance effect = MobEffectInstance.load(list.getCompound(i));
                if (effect != null)
                {
                    effects.add(effect);
                }
            }
        }
        player.setEffects(effects);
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
