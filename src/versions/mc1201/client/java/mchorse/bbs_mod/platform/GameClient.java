package mchorse.bbs_mod.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.server.packs.VanillaPackResources;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.world.entity.LivingEntity;

import com.mojang.brigadier.Message;

/** Small questions to the client that changed after 1.20.1. */
public final class GameClient
{
    private GameClient()
    {}

    public static boolean isDebugShown()
    {
        return Minecraft.getInstance().options.renderDebug;
    }

    /** Whether the screen is the menu of the pause, and not only the pause without it. */
    public static boolean isPauseMenu(Screen screen)
    {
        return screen instanceof PauseScreen;
    }

    public static Component textOf(Message message)
    {
        return ComponentUtils.fromMessage(message);
    }

    public static void moveCursor(EditBox field, int cursor)
    {
        field.moveCursorTo(cursor);
    }

    /** The player of the inventory screen, looking ahead. */
    public static void drawInventoryPlayer(GuiGraphicsExtractor context, LivingEntity player)
    {
        InventoryScreen.extractEntityInInventoryFollowsMouse(context, 51, 75, 30, 0F, 0F, player);
    }

    /** The layer the trims of the armor are drawn with. */
    public static RenderType trimLayer(boolean decal)
    {
        return Sheets.armorTrimsSheet();
    }

    public static VanillaPackResources vanillaData()
    {
        return new ServerPacksSource().getVanillaPack();
    }
}
