package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.mixin.client.PovCreativeScreenAccessor;
import mchorse.bbs_mod.mixin.client.PovHorseScreenAccessor;
import mchorse.bbs_mod.mixin.client.PovMerchantScreenAccessor;
import mchorse.bbs_mod.mixin.client.PovTextFieldAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.client.gui.screens.inventory.HorseInventoryScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.Identifier;
import net.minecraft.stats.RecipeBookSettings;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.ArrayList;
import java.util.List;

/** Native codecs preserve recipe/merchant components; opaque metadata is not exposed as raw JSON in the UI. */
public final class PovGuiMetadata
{
    public static String capture(Minecraft client, Screen screen)
    {
        CompoundTag data = new CompoundTag();
        CompoundTag recipes = RecipeBookSettings.MAP_CODEC.codec().encodeStart(NbtOps.INSTANCE, client.player.getRecipeBook().getBookSettings())
            .result().filter(CompoundTag.class::isInstance).map(CompoundTag.class::cast).orElseGet(CompoundTag::new);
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
            data.put("offers", MerchantOffers.CODEC.encodeStart(client.level.registryAccess().createSerializationContext(NbtOps.INSTANCE), handler.getOffers()).getOrThrow());
            data.putInt("experience", handler.getTraderXp());
            data.putInt("merchant_level", handler.getTraderLevel());
            data.putBoolean("leveled", handler.showProgressBar());
            data.putBoolean("refresh", handler.canRestock());
            data.putInt("trade", ((PovMerchantScreenAccessor) merchant).bbs$getPovTrade());
            ScrollableLayout tradeArea = ((PovMerchantScreenAccessor) merchant).bbs$getPovTradeArea();
            data.putInt("trade_scroll", tradeArea == null ? 0 : (int) Math.round(tradeArea.getScrollAmount()));
        }
        PovGuiMountAdapter.capture(screen, data);
        return data.toString();
    }

    public static CompoundTag decode(String text)
    {
        try
        {
            return text.isEmpty() ? new CompoundTag() : TagParser.parseCompoundFully(text);
        }
        catch (Exception ignored)
        {
            return new CompoundTag();
        }
    }

    public static void prepare(PovGuiPlayer player, CompoundTag data)
    {
        CompoundTag recipes = data.getCompound("recipes").orElseGet(CompoundTag::new);
        player.getRecipeBook().setBookSettings(RecipeBookSettings.MAP_CODEC.codec().parse(NbtOps.INSTANCE, recipes).result().orElseGet(RecipeBookSettings::new));
        player.getRecipeBook().rebuildCollections();
    }

    public static void apply(Screen screen, CompoundTag data)
    {
        Minecraft client = Minecraft.getInstance();
        if (screen instanceof CreativeModeInventoryScreen creative)
        {
            PovCreativeScreenAccessor target = (PovCreativeScreenAccessor) creative;
            Identifier id = Identifier.tryParse(data.getString("tab").orElse(""));
            CreativeModeTab tab = id == null ? null : BuiltInRegistries.CREATIVE_MODE_TAB.getValue(id);
            if (tab != null)
            {
                target.bbs$selectPovTab(tab);
            }
            target.bbs$setPovScroll(data.getFloat("scroll").orElse(0F));
            creative.getMenu().items.clear();
            for (int i = 0; i < Math.min(20000, data.getInt("entries").orElse(0)); i++)
            {
                creative.getMenu().items.add(ItemStack.EMPTY);
            }
        }
        if (screen instanceof MerchantScreen merchant)
        {
            MerchantMenu handler = merchant.getMenu();
            handler.setOffers(MerchantOffers.CODEC.parse(client.level.registryAccess().createSerializationContext(NbtOps.INSTANCE), data.getCompound("offers").orElseGet(CompoundTag::new))
                .result().orElseGet(MerchantOffers::new));
            handler.setXp(data.getInt("experience").orElse(0));
            handler.setMerchantLevel(data.getInt("merchant_level").orElse(0));
            handler.setShowProgressBar(data.getBoolean("leveled").orElse(false));
            handler.setCanRestock(data.getBoolean("refresh").orElse(false));
            int index = data.getInt("trade").orElse(0);
            handler.setSelectionHint(index);
            ((PovMerchantScreenAccessor) merchant).bbs$setPovTrade(index);
            ScrollableLayout tradeArea = ((PovMerchantScreenAccessor) merchant).bbs$getPovTradeArea();
            if (tradeArea != null)
            {
                tradeArea.setScrollAmount(data.getInt("trade_scroll").orElse(0));
            }
        }
        applyFields(screen, data);
    }

    public static void applyFields(Screen screen, CompoundTag data)
    {
        List<EditBox> fields = fields(screen);
        ListTag entries = data.getList("fields").orElseGet(ListTag::new);
        for (int i = 0; i < Math.min(fields.size(), entries.size()); i++)
        {
            EditBox field = fields.get(i);
            CompoundTag entry = entries.getCompound(i).orElseGet(CompoundTag::new);
            String text = entry.getString("text").orElse("");
            if (!field.getValue().equals(text))
            {
                field.setValue(text);
            }
            field.setCursorPosition(entry.getInt("cursor").orElse(0));
            field.setHighlightPos(entry.getInt("selection").orElse(0));
            field.setFocused(entry.getBoolean("focused").orElse(false));
        }
    }

    public static void selectTab(CompoundTag data)
    {
        Identifier id = Identifier.tryParse(data.getString("tab").orElse(""));
        CreativeModeTab tab = id == null ? null : BuiltInRegistries.CREATIVE_MODE_TAB.getValue(id);
        if (tab != null)
        {
            PovCreativeScreenAccessor.bbs$setPovTab(tab);
        }
    }

    public static String captureEffects(Minecraft client)
    {
        CompoundTag data = new CompoundTag();
        data.put("values", MobEffectInstance.CODEC.listOf().encodeStart(client.level.registryAccess().createSerializationContext(NbtOps.INSTANCE),
            List.copyOf(client.player.getActiveEffects())).getOrThrow());
        return data.toString();
    }

    public static String captureAnimation(Screen screen)
    {
        CompoundTag data = new CompoundTag();
        if (screen instanceof HorseInventoryScreen)
        {
            data.putInt("ticks", ((PovHorseScreenAccessor) screen).bbs$getPovMount().tickCount);
        }
        if (screen instanceof EnchantmentScreen book)
        {
            data.putFloat("next_page_angle", book.flip);
            data.putFloat("page_angle", book.oFlip);
            data.putFloat("approximate_page_angle", book.flipT);
            data.putFloat("page_rotation_speed", book.flipA);
            data.putFloat("next_page_turning_speed", book.open);
            data.putFloat("page_turning_speed", book.oOpen);
        }
        return data.toString();
    }

    public static void applyAnimation(Screen screen, String text)
    {
        if (screen instanceof HorseInventoryScreen)
        {
            ((PovHorseScreenAccessor) screen).bbs$getPovMount().tickCount = decode(text).getInt("ticks").orElse(0);
        }
        if (screen instanceof EnchantmentScreen book)
        {
            CompoundTag data = decode(text);
            book.flip = data.getFloat("next_page_angle").orElse(0F);
            book.oFlip = data.getFloat("page_angle").orElse(0F);
            book.flipT = data.getFloat("approximate_page_angle").orElse(0F);
            book.flipA = data.getFloat("page_rotation_speed").orElse(0F);
            book.open = data.getFloat("next_page_turning_speed").orElse(0F);
            book.oOpen = data.getFloat("page_turning_speed").orElse(0F);
        }
    }

    public static void applyEffects(PovGuiPlayer player, String text)
    {
        CompoundTag data = decode(text);
        player.setEffects(data.contains("values") ? MobEffectInstance.CODEC.listOf()
            .parse(player.level().registryAccess().createSerializationContext(NbtOps.INSTANCE), data.get("values")).result().orElseGet(List::of) : List.of());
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
