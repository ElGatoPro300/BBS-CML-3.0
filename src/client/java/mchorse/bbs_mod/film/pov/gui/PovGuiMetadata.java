package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.mixin.client.PovBookEditAccessor;
import mchorse.bbs_mod.mixin.client.PovCreativeScreenAccessor;
import mchorse.bbs_mod.mixin.client.PovHorseScreenAccessor;
import mchorse.bbs_mod.mixin.client.PovMerchantScreenAccessor;
import mchorse.bbs_mod.mixin.client.PovRecipeBookAccessor;
import mchorse.bbs_mod.mixin.client.PovTextFieldAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.ParentElement;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.BookEditScreen;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.EnchantmentScreen;
import net.minecraft.client.gui.screen.ingame.HorseScreen;
import net.minecraft.client.gui.screen.ingame.MerchantScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtString;
import net.minecraft.nbt.StringNbtReader;
import net.minecraft.recipe.book.RecipeBookOptions;
import net.minecraft.registry.Registries;
import net.minecraft.screen.MerchantScreenHandler;
import net.minecraft.util.Identifier;
import net.minecraft.village.TradeOfferList;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Native codecs preserve recipe/merchant components; opaque metadata is not exposed as raw JSON in the UI. */
public final class PovGuiMetadata
{
    public static String capture(MinecraftClient client, Screen screen)
    {
        NbtCompound data = new NbtCompound();
        NbtCompound recipes = new NbtCompound();
        client.player.getRecipeBook().getOptions().writeNbt(recipes);
        NbtList known = new NbtList();
        for (Identifier id : ((PovRecipeBookAccessor) client.player.getRecipeBook()).bbs$getPovKnownRecipes())
        {
            known.add(NbtString.of(id.toString()));
        }
        recipes.put("known", known);
        data.put("recipes", recipes);
        NbtList fields = new NbtList();
        for (TextFieldWidget field : fields(screen))
        {
            NbtCompound entry = new NbtCompound();
            entry.putString("text", field.getText());
            entry.putInt("cursor", field.getCursor());
            entry.putInt("selection", ((PovTextFieldAccessor) field).bbs$getPovSelectionEnd());
            entry.putBoolean("focused", field.isFocused());
            fields.add(entry);
        }
        data.put("fields", fields);
        if (screen instanceof CreativeInventoryScreen creative)
        {
            PovCreativeScreenAccessor source = (PovCreativeScreenAccessor) creative;
            data.putString("tab", Registries.ITEM_GROUP.getId(PovCreativeScreenAccessor.bbs$getPovTab()).toString());
            data.putFloat("scroll", source.bbs$getPovScroll());
            data.putBoolean("operator_tab", source.bbs$hasPovOperatorTab());
            data.putInt("entries", creative.getScreenHandler().itemList.size());
        }
        if (screen instanceof MerchantScreen merchant)
        {
            MerchantScreenHandler handler = merchant.getScreenHandler();
            data.put("offers", handler.getRecipes().toNbt());
            data.putInt("experience", handler.getExperience());
            data.putInt("merchant_level", handler.getLevelProgress());
            data.putBoolean("leveled", handler.isLeveled());
            data.putBoolean("refresh", handler.canRefreshTrades());
            data.putInt("trade", ((PovMerchantScreenAccessor) merchant).bbs$getPovTrade());
            data.putInt("trade_scroll", ((PovMerchantScreenAccessor) merchant).bbs$getPovTradeScroll());
        }
        PovGuiMountAdapter.capture(screen, data);
        return data.toString();
    }

    public static NbtCompound decode(String text)
    {
        try
        {
            return text.isEmpty() ? new NbtCompound() : StringNbtReader.parse(text);
        }
        catch (Exception ignored)
        {
            return new NbtCompound();
        }
    }

    public static void prepare(PovGuiPlayer player, NbtCompound data)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        NbtCompound recipes = data.getCompound("recipes");
        player.getRecipeBook().setOptions(RecipeBookOptions.fromNbt(recipes));
        Set<Identifier> known = ((PovRecipeBookAccessor) player.getRecipeBook()).bbs$getPovKnownRecipes();
        known.clear();
        for (NbtElement entry : recipes.getList("known", NbtElement.STRING_TYPE))
        {
            Identifier id = Identifier.tryParse(entry.asString());
            if (id != null)
            {
                known.add(id);
            }
        }
        player.getRecipeBook().reload(client.getNetworkHandler().getRecipeManager().values(), client.world.getRegistryManager());
    }

    public static void apply(Screen screen, NbtCompound data)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        if (screen instanceof CreativeInventoryScreen creative)
        {
            PovCreativeScreenAccessor target = (PovCreativeScreenAccessor) creative;
            Identifier id = Identifier.tryParse(data.getString("tab"));
            ItemGroup tab = id == null ? null : Registries.ITEM_GROUP.get(id);
            if (tab != null)
            {
                target.bbs$selectPovTab(tab);
            }
            target.bbs$setPovScroll(data.getFloat("scroll"));
            creative.getScreenHandler().itemList.clear();
            for (int i = 0; i < Math.min(20000, data.getInt("entries")); i++)
            {
                creative.getScreenHandler().itemList.add(ItemStack.EMPTY);
            }
        }
        if (screen instanceof MerchantScreen merchant)
        {
            MerchantScreenHandler handler = merchant.getScreenHandler();
            handler.setOffers(data.contains("offers", NbtElement.COMPOUND_TYPE)
                ? new TradeOfferList(data.getCompound("offers")) : new TradeOfferList());
            handler.setExperienceFromServer(data.getInt("experience"));
            handler.setLevelProgress(data.getInt("merchant_level"));
            handler.setLeveled(data.getBoolean("leveled"));
            handler.setCanRefreshTrades(data.getBoolean("refresh"));
            int index = data.getInt("trade");
            handler.setRecipeIndex(index);
            ((PovMerchantScreenAccessor) merchant).bbs$setPovTrade(index);
            ((PovMerchantScreenAccessor) merchant).bbs$setPovTradeScroll(data.getInt("trade_scroll"));
        }
        applyFields(screen, data);
    }

    public static void applyFields(Screen screen, NbtCompound data)
    {
        List<TextFieldWidget> fields = fields(screen);
        NbtList entries = data.getList("fields", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < Math.min(fields.size(), entries.size()); i++)
        {
            TextFieldWidget field = fields.get(i);
            NbtCompound entry = entries.getCompound(i);
            if (!field.getText().equals(entry.getString("text")))
            {
                field.setText(entry.getString("text"));
            }
            field.setCursor(entry.getInt("cursor"), false);
            field.setSelectionEnd(entry.getInt("selection"));
            field.setFocused(entry.getBoolean("focused"));
        }
    }

    public static void selectTab(NbtCompound data)
    {
        Identifier id = Identifier.tryParse(data.getString("tab"));
        ItemGroup tab = id == null ? null : Registries.ITEM_GROUP.get(id);
        if (tab != null)
        {
            PovCreativeScreenAccessor.bbs$setPovTab(tab);
        }
    }

    public static String captureEffects(MinecraftClient client)
    {
        NbtCompound data = new NbtCompound();
        NbtList list = new NbtList();
        for (StatusEffectInstance effect : client.player.getStatusEffects())
        {
            list.add(effect.writeNbt(new NbtCompound()));
        }
        data.put("values", list);
        return data.toString();
    }

    public static String captureAnimation(Screen screen)
    {
        NbtCompound data = new NbtCompound();
        if (screen instanceof HorseScreen)
        {
            data.putInt("ticks", ((PovHorseScreenAccessor) screen).bbs$getPovHorse().age);
        }
        if (screen instanceof EnchantmentScreen book)
        {
            data.putInt("ticks", book.ticks);
            data.putFloat("next_page_angle", book.nextPageAngle);
            data.putFloat("page_angle", book.pageAngle);
            data.putFloat("approximate_page_angle", book.approximatePageAngle);
            data.putFloat("page_rotation_speed", book.pageRotationSpeed);
            data.putFloat("next_page_turning_speed", book.nextPageTurningSpeed);
            data.putFloat("page_turning_speed", book.pageTurningSpeed);
        }
        else if (screen instanceof BookEditScreen editor)
        {
            data.putInt("ticks", ((PovBookEditAccessor) editor).bbs$getPovBookTicks());
        }
        return data.toString();
    }

    public static void applyAnimation(Screen screen, String text)
    {
        if (screen instanceof HorseScreen)
        {
            ((PovHorseScreenAccessor) screen).bbs$getPovHorse().age = decode(text).getInt("ticks");
        }
        if (screen instanceof EnchantmentScreen book)
        {
            NbtCompound data = decode(text);
            book.ticks = data.getInt("ticks");
            book.nextPageAngle = data.getFloat("next_page_angle");
            book.pageAngle = data.getFloat("page_angle");
            book.approximatePageAngle = data.getFloat("approximate_page_angle");
            book.pageRotationSpeed = data.getFloat("page_rotation_speed");
            book.nextPageTurningSpeed = data.getFloat("next_page_turning_speed");
            book.pageTurningSpeed = data.getFloat("page_turning_speed");
        }
        else if (screen instanceof BookEditScreen editor)
        {
            ((PovBookEditAccessor) editor).bbs$setPovBookTicks(decode(text).getInt("ticks"));
        }
    }

    public static void applyEffects(PovGuiPlayer player, String text)
    {
        NbtCompound data = decode(text);
        List<StatusEffectInstance> effects = new ArrayList<>();
        if (data.contains("values", NbtElement.LIST_TYPE))
        {
            NbtList list = data.getList("values", NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < list.size(); i++)
            {
                StatusEffectInstance effect = StatusEffectInstance.fromNbt(list.getCompound(i));
                if (effect != null)
                {
                    effects.add(effect);
                }
            }
        }
        player.setEffects(effects);
    }

    private static List<TextFieldWidget> fields(ParentElement parent)
    {
        List<TextFieldWidget> result = new ArrayList<>();
        collect(parent, result);
        return result;
    }

    private static void collect(ParentElement parent, List<TextFieldWidget> result)
    {
        for (Element element : parent.children())
        {
            if (element instanceof TextFieldWidget field)
            {
                result.add(field);
            }
            else if (element instanceof ParentElement child)
            {
                collect(child, result);
            }
        }
    }

    private PovGuiMetadata()
    {}
}
