package mchorse.bbs_mod.ui.model_blocks;

import mchorse.bbs_mod.platform.GameClient;
import mchorse.bbs_mod.platform.GuiDraws;
import mchorse.bbs_mod.platform.Ids;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Read-only inventory reference; it never opens a handler or moves a player stack. */
public final class ItemInventoryPreview
{
    public static final int WIDTH = 176;
    public static final int HEIGHT = 166;
    private static final ResourceLocation BACKGROUND = Ids.of("minecraft", "textures/gui/container/inventory.png");

    private ItemInventoryPreview()
    {}

    public static void background(GuiGraphics draw)
    {
        GuiDraws.picture(draw, BACKGROUND, 0, 0, 0F, 0F, WIDTH, HEIGHT, 256, 256);
        draw.flush();
    }

    public static void items(GuiGraphics draw, ItemStack edited)
    {
        Minecraft client = Minecraft.getInstance();

        if (client.player == null)
        {
            return;
        }

        Inventory inventory = client.player.getInventory();

        GameClient.drawInventoryPlayer(draw, client.player);

        for (int slot = 0; slot < 36; slot++)
        {
            int column = slot % 9;
            int y = slot < 9 ? 142 : 84 + (slot / 9 - 1) * 18;
            ItemStack stack = slot == inventory.selected ? edited : inventory.getItem(slot);

            draw.renderItem(stack, 8 + column * 18, y);
        }

        EquipmentSlot[] armor = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

        for (int i = 0; i < armor.length; i++)
        {
            draw.renderItem(client.player.getItemBySlot(armor[i]), 8, 8 + i * 18);
        }

        draw.renderItem(client.player.getOffhandItem(), 77, 62);
        int x = 7 + inventory.selected * 18;
        draw.renderOutline(x, 141, 18, 18, 0xFF55AAFF);
        draw.flush();
    }
}
