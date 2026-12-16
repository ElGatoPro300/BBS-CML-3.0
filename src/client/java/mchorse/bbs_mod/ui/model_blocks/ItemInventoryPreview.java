package mchorse.bbs_mod.ui.model_blocks;

import mchorse.bbs_mod.graphics.BbsRenderPipelines;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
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
        draw.blit(BbsRenderPipelines.GUI_TEXTURED, BACKGROUND, 0, 0, 0F, 0F, WIDTH, HEIGHT, 256, 256);
    }

    public static void items(GuiGraphicsExtractor draw, ItemStack edited)
    {
        Minecraft client = Minecraft.getInstance();

        if (client.player == null)
        {
            return;
        }

        Inventory inventory = client.player.getInventory();

        /* Inventory doll extract API changed in 26.4 deferred GUI */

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
