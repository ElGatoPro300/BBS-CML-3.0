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
        NbtCompound recipes = RecipeBookOptions.CODEC.codec().encodeStart(NbtOps.INSTANCE, client.player.getRecipeBook().getOptions())
            .result().filter(NbtCompound.class::isInstance).map(NbtCompound.class::cast).orElseGet(NbtCompound::new);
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
            data.put("offers", TradeOfferList.CODEC.encodeStart(client.world.getRegistryManager().getOps(NbtOps.INSTANCE), handler.getRecipes()).getOrThrow());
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
            return text.isEmpty() ? new NbtCompound() : StringNbtReader.readCompound(text);
        }
        catch (Exception ignored)
        {
            return new NbtCompound();
        }
    }

    public static void prepare(PovGuiPlayer player, NbtCompound data)
    {
        NbtCompound recipes = data.getCompound("recipes").orElseGet(NbtCompound::new);
        player.getRecipeBook().setOptions(RecipeBookOptions.CODEC.codec().parse(NbtOps.INSTANCE, recipes).result().orElseGet(RecipeBookOptions::new));
        Set<Identifier> known = ((PovRecipeBookAccessor) player.getRecipeBook()).bbs$getPovKnownRecipes();
        known.clear();
        for (NbtElement entry : recipes.getList("known").orElseGet(NbtList::new))
        {
            Identifier id = Identifier.tryParse(entry.asString().orElse(""));
            if (id != null)
            {
                known.add(id);
            }
        }
        player.getRecipeBook().refresh();
    }

    public static void apply(Screen screen, NbtCompound data)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        if (screen instanceof CreativeInventoryScreen creative)
        {
            PovCreativeScreenAccessor target = (PovCreativeScreenAccessor) creative;
            Identifier id = Identifier.tryParse(data.getString("tab").orElse(""));
            ItemGroup tab = id == null ? null : Registries.ITEM_GROUP.get(id);
            if (tab != null)
            {
                target.bbs$selectPovTab(tab);
            }
            target.bbs$setPovScroll(data.getFloat("scroll").orElse(0F));
            creative.getScreenHandler().itemList.clear();
            for (int i = 0; i < Math.min(20000, data.getInt("entries").orElse(0)); i++)
            {
                creative.getScreenHandler().itemList.add(ItemStack.EMPTY);
            }
        }
        if (screen instanceof MerchantScreen merchant)
        {
            MerchantScreenHandler handler = merchant.getScreenHandler();
            handler.setOffers(TradeOfferList.CODEC.parse(client.world.getRegistryManager().getOps(NbtOps.INSTANCE), data.getCompound("offers").orElseGet(NbtCompound::new))
                .result().orElseGet(TradeOfferList::new));
            handler.setExperienceFromServer(data.getInt("experience").orElse(0));
            handler.setLevelProgress(data.getInt("merchant_level").orElse(0));
            handler.setLeveled(data.getBoolean("leveled").orElse(false));
            handler.setCanRefreshTrades(data.getBoolean("refresh").orElse(false));
            int index = data.getInt("trade").orElse(0);
            handler.setRecipeIndex(index);
            ((PovMerchantScreenAccessor) merchant).bbs$setPovTrade(index);
            ((PovMerchantScreenAccessor) merchant).bbs$setPovTradeScroll(data.getInt("trade_scroll").orElse(0));
        }
        applyFields(screen, data);
    }

    public static void applyFields(Screen screen, NbtCompound data)
    {
        List<TextFieldWidget> fields = fields(screen);
        NbtList entries = data.getList("fields").orElseGet(NbtList::new);
        for (int i = 0; i < Math.min(fields.size(), entries.size()); i++)
        {
            TextFieldWidget field = fields.get(i);
            NbtCompound entry = entries.getCompound(i).orElseGet(NbtCompound::new);
            String text = entry.getString("text").orElse("");
            if (!field.getText().equals(text))
            {
                field.setText(text);
            }
            field.setCursor(entry.getInt("cursor").orElse(0), false);
            field.setSelectionEnd(entry.getInt("selection").orElse(0));
            field.setFocused(entry.getBoolean("focused").orElse(false));
        }
    }

    public static void selectTab(NbtCompound data)
    {
        Identifier id = Identifier.tryParse(data.getString("tab").orElse(""));
        ItemGroup tab = id == null ? null : Registries.ITEM_GROUP.get(id);
        if (tab != null)
        {
            PovCreativeScreenAccessor.bbs$setPovTab(tab);
        }
    }

    public static String captureEffects(MinecraftClient client)
    {
        NbtCompound data = new NbtCompound();
        data.put("values", StatusEffectInstance.CODEC.listOf().encodeStart(client.world.getRegistryManager().getOps(NbtOps.INSTANCE),
            List.copyOf(client.player.getStatusEffects())).getOrThrow());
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
            ((PovHorseScreenAccessor) screen).bbs$getPovHorse().age = decode(text).getInt("ticks").orElse(0);
        }
        if (screen instanceof EnchantmentScreen book)
        {
            NbtCompound data = decode(text);
            book.nextPageAngle = data.getFloat("next_page_angle").orElse(0F);
            book.pageAngle = data.getFloat("page_angle").orElse(0F);
            book.approximatePageAngle = data.getFloat("approximate_page_angle").orElse(0F);
            book.pageRotationSpeed = data.getFloat("page_rotation_speed").orElse(0F);
            book.nextPageTurningSpeed = data.getFloat("next_page_turning_speed").orElse(0F);
            book.pageTurningSpeed = data.getFloat("page_turning_speed").orElse(0F);
        }
        else if (screen instanceof BookEditScreen editor)
        {
            ((PovBookEditAccessor) editor).bbs$setPovBookTicks(decode(text).getInt("ticks").orElse(0));
        }
    }

    public static void applyEffects(PovGuiPlayer player, String text)
    {
        NbtCompound data = decode(text);
        player.setEffects(data.contains("values") ? StatusEffectInstance.CODEC.listOf()
            .parse(player.getEntityWorld().getRegistryManager().getOps(NbtOps.INSTANCE), data.get("values")).result().orElseGet(List::of) : List.of());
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
