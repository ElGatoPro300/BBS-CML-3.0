package mchorse.bbs_mod.ui.forms.editors.panels.widgets;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.platform.GuiMatrices;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.tooltips.LabelTooltip;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Interactive player inventory grid (equipment quick-slots, 3x9 main inventory,
 * and 1x9 hotbar) for picking items directly from the local player.
 */
public class UIPlayerInventoryGrid extends UIElement
{
    private static final int COLUMNS = 9;
    private static final int MAIN_ROWS = 3;
    private static final int HOTBAR_OFFSET = 0;
    private static final int MAIN_OFFSET = 9;
    private static final int SLOT_SIZE = 18;
    private static final int SLOT_GAP = 2;
    private static final int HEADER_HEIGHT = 18;
    private static final int HEADER_GAP = 4;
    private static final int SECTION_GAP = 5;
    private static final int PADDING = 4;
    private static final int SELECTED_BORDER = 0xFFFFCC55;

    private static final EquipmentSlot[] ARMOR_SLOTS = {
        EquipmentSlot.HEAD,
        EquipmentSlot.CHEST,
        EquipmentSlot.LEGS,
        EquipmentSlot.FEET
    };

    public static final int GRID_HEIGHT =
        PADDING * 2
            + HEADER_HEIGHT
            + HEADER_GAP
            + MAIN_ROWS * SLOT_SIZE + (MAIN_ROWS - 1) * SLOT_GAP
            + SECTION_GAP
            + SLOT_SIZE;

    private final Consumer<ItemStack> callback;
    private ItemStack hoveredStack = ItemStack.EMPTY;

    public UIPlayerInventoryGrid(Consumer<ItemStack> callback)
    {
        this.callback = callback;
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (!this.area.isInside(context) || context.mouseButton != 0)
        {
            return false;
        }

        SlotEntry slot = this.findSlotAt(context.mouseX, context.mouseY);

        if (slot == null)
        {
            return false;
        }

        if (!slot.stack.isEmpty() && this.callback != null)
        {
            this.callback.accept(slot.stack.copy());
        }

        return true;
    }

    @Override
    public void render(UIContext context)
    {
        this.renderContainer(context);
        super.render(context);

        List<SlotEntry> slots = this.collectSlots();

        if (slots.isEmpty())
        {
            return;
        }

        int gridWidth = COLUMNS * SLOT_SIZE + (COLUMNS - 1) * SLOT_GAP;
        int startX = this.area.mx(gridWidth);
        int topY = this.area.y + PADDING;

        FontRenderer font = context.batcher.getFont();
        String title = font.limitToWidth(UIKeys.ACTIONS_INVENTORY.get(), Math.max(8, gridWidth - 104));

        context.batcher.textShadow(title, startX, topY + (HEADER_HEIGHT - font.getHeight()) / 2, Colors.LIGHTER_GRAY);

        int mainY = topY + HEADER_HEIGHT + HEADER_GAP;
        int dividerY = mainY + MAIN_ROWS * SLOT_SIZE + (MAIN_ROWS - 1) * SLOT_GAP + 2;
        int dividerColor = BBSSettings.isSurfaceBlur()
            ? 0x26ffffff
            : BBSSettings.outlineFor(BBSSettings.surfaceRecessed());

        context.batcher.box(startX, dividerY, startX + gridWidth, dividerY + 1, dividerColor);

        SlotEntry hovered = null;

        for (SlotEntry entry : slots)
        {
            boolean isHovered = entry.contains(context.mouseX, context.mouseY);

            if (isHovered && !entry.stack.isEmpty())
            {
                hovered = entry;
            }

            this.renderSlot(context, entry, isHovered);
        }

        if (hovered != null)
        {
            this.hoveredStack = hovered.stack;
            context.tooltip.set(context, this);
        }
        else if (this.area.isInside(context))
        {
            this.hoveredStack = ItemStack.EMPTY;
            context.resetTooltip();
        }
    }

    @Override
    public void renderTooltip(UIContext context, Area area)
    {
        if (!this.hoveredStack.isEmpty())
        {
            context.tooltip.render(new LabelTooltip(IKey.constant(this.hoveredStack.getHoverName().getString()), Direction.TOP), context);
        }
    }

    private void renderContainer(UIContext context)
    {
        boolean blur = BBSSettings.isSurfaceBlur();
        int bg = blur ? 0x24000000 : BBSSettings.surfaceDark();
        int outline = blur ? 0x24ffffff : BBSSettings.outlineFor(bg);

        this.area.render(context.batcher, bg);
        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), outline);
    }

    private void renderSlot(UIContext context, SlotEntry entry, boolean hover)
    {
        boolean blur = BBSSettings.isSurfaceBlur();
        int fill = blur ? 0x36000000 : BBSSettings.surfaceRecessed();
        int restOutline = blur ? 0x2cffffff : BBSSettings.outlineFor(fill);
        int border = hover
            ? BBSSettings.primaryColor(Colors.A100)
            : (entry.selected ? SELECTED_BORDER : restOutline);

        context.batcher.box(entry.x, entry.y, entry.x + SLOT_SIZE, entry.y + SLOT_SIZE, fill);
        context.batcher.outline(entry.x, entry.y, entry.x + SLOT_SIZE, entry.y + SLOT_SIZE, border);

        if (!entry.stack.isEmpty())
        {
            GuiGraphicsExtractor graphics = context.batcher.getContext();
            CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

            GuiMatrices.push(graphics);
            consumers.setUI(true);
            context.batcher.getContext().item(entry.stack, entry.x + 1, entry.y + 1);
            context.batcher.getContext().itemDecorations(context.batcher.getFont().getRenderer(), entry.stack, entry.x + 1, entry.y + 1);
            consumers.setUI(false);
            GuiMatrices.pop(graphics);
        }
    }

    private SlotEntry findSlotAt(int mouseX, int mouseY)
    {
        for (SlotEntry entry : this.collectSlots())
        {
            if (entry.contains(mouseX, mouseY))
            {
                return entry;
            }
        }

        return null;
    }

    private List<SlotEntry> collectSlots()
    {
        Minecraft mc = Minecraft.getInstance();

        if (mc == null || mc.player == null)
        {
            return List.of();
        }

        Player player = mc.player;
        Inventory inventory = player.getInventory();
        int gridWidth = COLUMNS * SLOT_SIZE + (COLUMNS - 1) * SLOT_GAP;
        int startX = this.area.mx(gridWidth);
        int topY = this.area.y + PADDING;

        List<SlotEntry> slots = new ArrayList<>(41);

        /* Offhand + 4 armor quick-slots right-aligned on the header row */
        int equipCount = 1 + ARMOR_SLOTS.length;
        int equipStartX = startX + gridWidth - (equipCount * SLOT_SIZE + (equipCount - 1) * SLOT_GAP);

        slots.add(new SlotEntry(equipStartX, topY, player.getOffhandItem(), false));

        for (int i = 0; i < ARMOR_SLOTS.length; i++)
        {
            int x = equipStartX + (i + 1) * (SLOT_SIZE + SLOT_GAP);

            slots.add(new SlotEntry(x, topY, player.getItemBySlot(ARMOR_SLOTS[i]), false));
        }

        /* 3x9 main inventory (slots 9..35) */
        int mainY = topY + HEADER_HEIGHT + HEADER_GAP;

        for (int row = 0; row < MAIN_ROWS; row++)
        {
            for (int col = 0; col < COLUMNS; col++)
            {
                int slotIndex = MAIN_OFFSET + row * COLUMNS + col;
                int x = startX + col * (SLOT_SIZE + SLOT_GAP);
                int y = mainY + row * (SLOT_SIZE + SLOT_GAP);

                slots.add(new SlotEntry(x, y, inventory.getItem(slotIndex), false));
            }
        }

        /* 1x9 hotbar (slots 0..8) */
        int hotbarY = mainY + MAIN_ROWS * SLOT_SIZE + (MAIN_ROWS - 1) * SLOT_GAP + SECTION_GAP;

        for (int col = 0; col < COLUMNS; col++)
        {
            int slotIndex = HOTBAR_OFFSET + col;
            int x = startX + col * (SLOT_SIZE + SLOT_GAP);

            slots.add(new SlotEntry(x, hotbarY, inventory.getItem(slotIndex), col == inventory.selected));
        }

        return slots;
    }

    private static final class SlotEntry
    {
        private final int x;
        private final int y;
        private final ItemStack stack;
        private final boolean selected;

        private SlotEntry(int x, int y, ItemStack stack, boolean selected)
        {
            this.x = x;
            this.y = y;
            this.stack = stack;
            this.selected = selected;
        }

        private boolean contains(int mouseX, int mouseY)
        {
            return mouseX >= this.x && mouseX < this.x + SLOT_SIZE
                && mouseY >= this.y && mouseY < this.y + SLOT_SIZE;
        }
    }
}
