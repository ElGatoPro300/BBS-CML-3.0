package mchorse.bbs_mod.ui.model_blocks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

/** Read-only inventory reference; it never opens a handler or moves a player stack. */
public final class ItemInventoryPreview
{
    public static final int WIDTH = 176;
    public static final int HEIGHT = 166;
    private static final Identifier BACKGROUND = Identifier.ofVanilla("textures/gui/container/inventory.png");

    private ItemInventoryPreview()
    {}

    public static void background(DrawContext draw)
    {
        draw.drawTexture(RenderPipelines.GUI_TEXTURED, BACKGROUND, 0, 0, 0F, 0F, WIDTH, HEIGHT, 256, 256);
    }

    public static void items(DrawContext draw, ItemStack edited)
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (client.player == null)
        {
            return;
        }

        PlayerInventory inventory = client.player.getInventory();

        InventoryScreen.drawEntity(draw, 26, 8, 75, 78, 30, 0.0625F, 51F, 40F, client.player);

        for (int slot = 0; slot < 36; slot++)
        {
            int column = slot % 9;
            int y = slot < 9 ? 142 : 84 + (slot / 9 - 1) * 18;
            ItemStack stack = slot == inventory.selectedSlot ? edited : inventory.getStack(slot);

            draw.drawItem(stack, 8 + column * 18, y);
        }

        EquipmentSlot[] armor = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

        for (int i = 0; i < armor.length; i++)
        {
            draw.drawItem(client.player.getEquippedStack(armor[i]), 8, 8 + i * 18);
        }

        draw.drawItem(client.player.getOffHandStack(), 77, 62);
        int x = 7 + inventory.selectedSlot * 18;
        draw.fill(x, 141, x + 18, 142, 0xFF55AAFF);
        draw.fill(x, 141 + 17, x + 18, 141 + 18, 0xFF55AAFF);
        draw.fill(x, 142, x + 1, 141 + 17, 0xFF55AAFF);
        draw.fill(x + 17, 142, x + 18, 141 + 17, 0xFF55AAFF);
    }
}
