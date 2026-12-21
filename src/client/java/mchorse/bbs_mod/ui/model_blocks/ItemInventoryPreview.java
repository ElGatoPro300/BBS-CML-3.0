package mchorse.bbs_mod.ui.model_blocks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Read-only inventory reference; it never opens a handler or moves a player stack. */
public final class ItemInventoryPreview
{
    public static final int WIDTH = 176;
    public static final int HEIGHT = 166;
    private static final Identifier BACKGROUND = Identifier.withDefaultNamespace("textures/gui/container/inventory.png");

    private ItemInventoryPreview()
    {}

    public static void background(GuiGraphicsExtractor draw)
    {
        draw.blit(RenderPipelines.GUI_TEXTURED, BACKGROUND, 0, 0, 0F, 0F, WIDTH, HEIGHT, 256, 256);
    }

    public static void items(GuiGraphicsExtractor draw, ItemStack edited, float originX, float originY, float scale)
    {
        Minecraft client = Minecraft.getInstance();

        if (client.player == null)
        {
            return;
        }

        Inventory inventory = client.player.getInventory();
        int entityX1 = Math.round(originX + 26F * scale);
        int entityY1 = Math.round(originY + 8F * scale);
        int entityX2 = Math.round(originX + 75F * scale);
        int entityY2 = Math.round(originY + 78F * scale);
        int entitySize = Math.max(1, Math.round(30F * scale));

        /* InventoryScreen.extractEntityInInventoryFollowsMouse submits screen-space GUI coordinates and ignores pose matrices. */
        InventoryScreen.extractEntityInInventoryFollowsMouse(draw, entityX1, entityY1, entityX2, entityY2, entitySize, 0.0625F, originX + 51F * scale, originY + 40F * scale, client.player);

        for (int slot = 0; slot < 36; slot++)
        {
            int column = slot % 9;
            int y = slot < 9 ? 142 : 84 + (slot / 9 - 1) * 18;
            ItemStack stack = slot == inventory.selected ? edited : inventory.getItem(slot);

            draw.item(stack, 8 + column * 18, y);
        }

        EquipmentSlot[] armor = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

        for (int i = 0; i < armor.length; i++)
        {
            draw.item(client.player.getItemBySlot(armor[i]), 8, 8 + i * 18);
        }

        draw.item(client.player.getOffhandItem(), 77, 62);
        int x = 7 + inventory.selected * 18;
        draw.fill(x, 141, x + 18, 142, 0xFF55AAFF);
        draw.fill(x, 141 + 17, x + 18, 141 + 18, 0xFF55AAFF);
        draw.fill(x, 142, x + 1, 141 + 17, 0xFF55AAFF);
        draw.fill(x + 17, 142, x + 18, 141 + 17, 0xFF55AAFF);
    }
}
