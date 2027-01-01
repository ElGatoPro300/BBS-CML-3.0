package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.NaturalOrderComparator;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimPattern;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Visual picker for Armor Trim patterns and materials displaying each entry's actual
 * Minecraft item icon (smithing template or mineral), localized name, and color swatch.
 */
public final class UITrimOverlayPanel extends UIOverlayPanel
{
    private static final int ROW_HEIGHT = 24;

    private record TrimEntry(String id, String displayName, ItemStack icon, int swatchColor)
    {}

    private final UISearchList<TrimEntry> searchList;
    private final TrimList trimList;

    public static void openPattern(
        UIContext context,
        Registry<TrimPattern> registry,
        String currentId,
        Consumer<String> callback
    )
    {
        List<TrimEntry> entries = new ArrayList<>();

        for (Identifier id : registry.keySet())
        {
            TrimPattern pattern = registry.getValue(id);

            if (pattern == null)
            {
                continue;
            }

            Component desc = pattern.description();
            String name = desc != null ? desc.getString() : id.toString();
            Item templateItem = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(id.getNamespace(), id.getPath() + "_armor_trim_smithing_template"));
            ItemStack stack = templateItem != Items.AIR
                ? new ItemStack(templateItem)
                : ItemStack.EMPTY;

            entries.add(new TrimEntry(id.toString(), name, stack, 0));
        }

        entries.sort((a, b) -> NaturalOrderComparator.compare(true, a.displayName(), b.displayName()));

        UITrimOverlayPanel panel = new UITrimOverlayPanel(UIKeys.FORMS_EDITORS_ITEM_TRIM_PATTERN, entries, currentId, callback);

        UIOverlay.addOverlay(context, panel, 340, 0.6F);
    }

    public static void openMaterial(
        UIContext context,
        Registry<TrimMaterial> registry,
        String currentId,
        Consumer<String> callback
    )
    {
        List<TrimEntry> entries = new ArrayList<>();

        for (Identifier id : registry.keySet())
        {
            TrimMaterial material = registry.getValue(id);

            if (material == null)
            {
                continue;
            }

            Component desc = material.description();
            String name = desc != null ? desc.getString() : id.toString();
            ItemStack stack = resolveMaterialIcon(id);
            TextColor textColor = desc != null ? desc.getStyle().getColor() : null;
            int swatch = textColor != null ? (Colors.A100 | (textColor.getValue() & 0xFFFFFF)) : 0;

            entries.add(new TrimEntry(id.toString(), name, stack, swatch));
        }

        entries.sort((a, b) -> NaturalOrderComparator.compare(true, a.displayName(), b.displayName()));

        UITrimOverlayPanel panel = new UITrimOverlayPanel(UIKeys.FORMS_EDITORS_ITEM_TRIM_MATERIAL, entries, currentId, callback);

        UIOverlay.addOverlay(context, panel, 340, 0.6F);
    }

    private static ItemStack resolveMaterialIcon(Identifier id)
    {
        String path = id.getPath();
        String itemPath = switch (path)
        {
            case "iron", "gold", "copper", "netherite" -> path + "_ingot";
            case "amethyst" -> "amethyst_shard";
            case "lapis" -> "lapis_lazuli";
            case "resin" -> "resin_brick";
            default -> path;
        };
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(id.getNamespace(), itemPath));

        return item != Items.AIR ? new ItemStack(item) : ItemStack.EMPTY;
    }

    private UITrimOverlayPanel(IKey title, List<TrimEntry> entries, String currentId, Consumer<String> callback)
    {
        super(title);

        this.resizable(300, 200);

        this.trimList = new TrimList((list) ->
        {
            if (!list.isEmpty() && callback != null)
            {
                callback.accept(list.get(0).id());
            }
        });
        this.trimList.background();
        this.trimList.add(entries);
        this.trimList.selectById(currentId);

        this.searchList = new UISearchList<>(this.trimList);
        this.searchList.label(UIKeys.GENERAL_SEARCH);
        this.searchList.relative(this.content).xy(6, 6).w(1F, -12).h(1F, -12);

        this.content.add(this.searchList);
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.getContext().focus(this.searchList.search);
    }

    private static final class TrimList extends UIList<TrimEntry>
    {
        private TrimList(Consumer<List<TrimEntry>> callback)
        {
            super(callback);

            this.scroll.scrollItemSize = ROW_HEIGHT;
            this.scroll.scrollSpeed *= 2;
        }

        private void selectById(String id)
        {
            if (id == null || id.isEmpty())
            {
                return;
            }

            for (int i = 0; i < this.list.size(); i++)
            {
                if (id.equals(this.list.get(i).id()))
                {
                    this.setIndex(i);
                    this.scroll.scrollIntoView(i * this.scroll.scrollItemSize, this.scroll.scrollItemSize);

                    return;
                }
            }
        }

        @Override
        protected String elementToString(UIContext context, int i, TrimEntry element)
        {
            return element == null ? "" : element.displayName() + " " + element.id();
        }

        @Override
        protected void renderElementPart(UIContext context, TrimEntry element, int i, int x, int y, boolean hover, boolean selected)
        {
            if (element == null)
            {
                return;
            }

            int cursorX = x + 6;

            if (element.swatchColor() != 0)
            {
                context.batcher.box(cursorX, y + 4, cursorX + 4, y + ROW_HEIGHT - 4, element.swatchColor());
                cursorX += 8;
            }

            if (!element.icon().isEmpty())
            {
                context.batcher.getContext().renderItem(element.icon(), cursorX, y + 4);
                cursorX += 20;
            }

            FontRenderer font = context.batcher.getFont();
            int availW = Math.max(0, this.area.w - (cursorX - x) - 12);
            int idW = font.getWidth(element.id());
            int nameMaxW = Math.max(40, availW - Math.min(idW + 10, availW / 2));
            String name = font.limitToWidth(element.displayName(), nameMaxW);
            int textY = y + (ROW_HEIGHT - font.getHeight()) / 2;

            context.batcher.textShadow(name, cursorX, textY, hover ? Colors.HIGHLIGHT : Colors.WHITE);

            int remainingW = availW - font.getWidth(name) - 10;

            if (remainingW > 30)
            {
                String idTrimmed = font.limitToWidth(element.id(), remainingW);

                context.batcher.text(idTrimmed, x + this.area.w - font.getWidth(idTrimmed) - 10, textY, Colors.LIGHTEST_GRAY);
            }
        }
    }
}
