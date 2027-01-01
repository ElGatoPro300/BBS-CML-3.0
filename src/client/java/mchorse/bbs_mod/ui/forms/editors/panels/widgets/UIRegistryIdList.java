package mchorse.bbs_mod.ui.forms.editors.panels.widgets;

import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.platform.GameRegistries;
import mchorse.bbs_mod.platform.GuiMatrices;
import mchorse.bbs_mod.platform.Ids;
import mchorse.bbs_mod.settings.values.ui.KeyFavorites;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIUnifiedPickOverlayPanel.PickerMode;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Item/Block registry list displaying a 16x16 icon slot, localized display name,
 * muted registry ID, and an inline favorite star toggle.
 */
final class UIRegistryIdList extends UIStringList
{
    private static final int LIST_ROW_HEIGHT = 32;
    private static final int LIST_ICON_SLOT = 18;
    private static final int LIST_ICON_GAP = 4;
    private static final int STAR_ZONE_WIDTH = 22;
    private static final int STAR_ACTIVE_COLOR = 0xffffc845;
    private static final int STAR_INACTIVE_COLOR = 0x88aab3c2;

    static final List<String> ITEM_IDS = new ArrayList<>();
    static final List<String> BLOCK_IDS = new ArrayList<>();

    private static final Map<String, String> ITEM_LABEL_CACHE = new HashMap<>();
    private static final Map<String, String> BLOCK_LABEL_CACHE = new HashMap<>();
    private static final Map<String, ItemStack> PREVIEW_STACK_CACHE = new HashMap<>();

    private final PickerMode mode;
    private final ValueStringKeys favoritesStore;
    private final Consumer<String> onToggleFavorite;

    static
    {
        for (ResourceKey<Item> key : BuiltInRegistries.ITEM.registryKeySet())
        {
            ITEM_IDS.add(key.location().toString());
        }

        for (ResourceKey<Block> key : BuiltInRegistries.BLOCK.registryKeySet())
        {
            BLOCK_IDS.add(key.location().toString());
        }

        ITEM_IDS.sort(String::compareToIgnoreCase);
        BLOCK_IDS.sort(String::compareToIgnoreCase);
    }

    static String labelFor(PickerMode mode, String id)
    {
        return mode == PickerMode.ITEM ? itemLabel(id) : blockLabel(id);
    }

    static String itemLabel(String id)
    {
        String cacheKey = minecraftLanguageKey() + "\0" + id;

        return ITEM_LABEL_CACHE.computeIfAbsent(cacheKey, (k) ->
        {
            try
            {
                Item item = GameRegistries.value(BuiltInRegistries.ITEM, Ids.parse(id));

                return new ItemStack(item).getHoverName().getString();
            }
            catch (Exception e)
            {
                return id;
            }
        });
    }

    static String blockLabel(String id)
    {
        String cacheKey = minecraftLanguageKey() + "\0" + id;

        return BLOCK_LABEL_CACHE.computeIfAbsent(cacheKey, (k) ->
        {
            try
            {
                return GameRegistries.value(BuiltInRegistries.BLOCK, Ids.parse(id)).getName().getString();
            }
            catch (Exception e)
            {
                return id;
            }
        });
    }

    static ItemStack previewStackFor(PickerMode mode, String id)
    {
        return PREVIEW_STACK_CACHE.computeIfAbsent(mode.name() + "\0" + id, (k) ->
        {
            try
            {
                Identifier rid = Ids.parse(id);

                if (mode == PickerMode.ITEM)
                {
                    return new ItemStack(GameRegistries.value(BuiltInRegistries.ITEM, rid));
                }

                Block block = GameRegistries.value(BuiltInRegistries.BLOCK, rid);
                Item item = block.asItem();

                return item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
            }
            catch (Exception e)
            {
                return ItemStack.EMPTY;
            }
        });
    }

    private static String minecraftLanguageKey()
    {
        Minecraft mc = Minecraft.getInstance();

        if (mc == null || mc.options == null)
        {
            return "en_us";
        }

        String lang = mc.options.languageCode;

        return lang == null || lang.isEmpty() ? "en_us" : lang;
    }

    UIRegistryIdList(
        Consumer<List<String>> callback,
        PickerMode mode,
        ValueStringKeys favoritesStore,
        Consumer<String> onToggleFavorite
    )
    {
        super(callback);

        this.mode = mode;
        this.favoritesStore = favoritesStore;
        this.onToggleFavorite = onToggleFavorite;
        this.scroll.scrollItemSize = LIST_ROW_HEIGHT;
        this.scroll.scrollSpeed *= 2;
    }

    @Override
    protected String elementToString(UIContext context, int i, String element)
    {
        return labelFor(this.mode, element) + " " + element;
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.area.isInside(context) && context.mouseButton == 0 && this.isInsideStarZone(context.mouseX))
        {
            String clicked = this.getElementAt(this.scroll.getIndex(context.mouseX, context.mouseY));

            if (clicked != null && this.onToggleFavorite != null)
            {
                this.onToggleFavorite.accept(clicked);

                return true;
            }
        }

        return super.subMouseClicked(context);
    }

    @Override
    protected void renderElementPart(UIContext context, String element, int i, int x, int y, boolean hover, boolean selected)
    {
        FontRenderer font = context.batcher.getFont();
        int lineH = font.getHeight();
        int iconLeft = x + LIST_ICON_GAP;
        int iconTop = y + (this.scroll.scrollItemSize - LIST_ICON_SLOT) / 2;

        context.batcher.box(iconLeft, iconTop, iconLeft + LIST_ICON_SLOT, iconTop + LIST_ICON_SLOT, Colors.A25);
        context.batcher.box(iconLeft + 1, iconTop + 1, iconLeft + LIST_ICON_SLOT - 1, iconTop + LIST_ICON_SLOT - 1, Colors.A12);

        ItemStack stack = previewStackFor(this.mode, element);

        if (!stack.isEmpty())
        {
            GuiGraphics graphics = context.batcher.getContext();
            CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

            GuiMatrices.push(graphics);
            consumers.setUI(true);
            context.batcher.getContext().renderItem(stack, iconLeft + 1, iconTop + 1);
            context.batcher.getContext().renderItemDecorations(context.batcher.getFont().getRenderer(), stack, iconLeft + 1, iconTop + 1);
            consumers.setUI(false);
            GuiMatrices.pop(graphics);
        }

        int scrollbar = this.scroll.scrollSize > this.area.h ? 8 : 0;
        int textX = iconLeft + LIST_ICON_SLOT + LIST_ICON_GAP;
        int maxW = Math.max(8, this.area.w - (textX - x) - scrollbar - STAR_ZONE_WIDTH - 4);
        String title = font.limitToWidth(labelFor(this.mode, element), maxW);
        String idLine = font.limitToWidth(element, maxW);
        int colorTitle = hover ? Colors.HIGHLIGHT : Colors.WHITE;
        int colorId = hover ? Colors.LIGHTER_GRAY : Colors.GRAY;
        int padY = Math.max(2, (this.scroll.scrollItemSize - (lineH * 2 + 2)) / 2);

        context.batcher.textShadow(title, textX, y + padY, colorTitle);
        context.batcher.textShadow(idLine, textX, y + padY + lineH + 1, colorId);

        boolean favorite = KeyFavorites.isFavorite(this.favoritesStore, element);

        if (favorite || hover || selected)
        {
            int starX = x + this.area.w - scrollbar - STAR_ZONE_WIDTH / 2;
            int starY = y + this.scroll.scrollItemSize / 2;
            boolean starHover = hover && this.isInsideStarZone(context.mouseX);
            int starColor = favorite ? STAR_ACTIVE_COLOR : (starHover ? Colors.WHITE : STAR_INACTIVE_COLOR);

            context.batcher.icon(Icons.FAVORITE, starColor, starX, starY, 0.5F, 0.5F);
        }
    }

    private boolean isInsideStarZone(int mouseX)
    {
        int scrollbar = this.scroll.scrollSize > this.area.h ? 8 : 0;
        int right = this.area.ex() - scrollbar;

        return mouseX >= right - STAR_ZONE_WIDTH && mouseX < right;
    }
}
