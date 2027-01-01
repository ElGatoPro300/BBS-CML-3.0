package mchorse.bbs_mod.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.VanillaPackResources;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.armortrim.ArmorTrim;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.brigadier.Message;

/** Small questions to the client that changed after 1.20.1. */
public final class GameClient
{
    private GameClient()
    {}

    public static boolean isDebugShown()
    {
        return Minecraft.getInstance().getDebugOverlay().showDebugScreen();
    }

    /** Whether the screen is the menu of the pause, and not only the pause without it. */
    public static boolean isPauseMenu(Screen screen)
    {
        return screen instanceof PauseScreen menu && menu.showsPauseMenu();
    }

    public static Component textOf(Message message)
    {
        return Component.translationArg(message);
    }

    public static void moveCursor(EditBox field, int cursor)
    {
        field.moveCursorTo(cursor, false);
    }

    /** The player of the inventory screen, looking ahead. */
    public static void drawInventoryPlayer(GuiGraphics context, LivingEntity player)
    {
        InventoryScreen.renderEntityInInventoryFollowsMouse(context, 26, 8, 75, 78, 30, 0.0625F, 51F, 40F, player);
    }

    public static VertexConsumer trim(TextureAtlasSprite sprite, MultiBufferSource consumers, ArmorTrim trim)
    {
        return sprite.wrap(consumers.getBuffer(Sheets.armorTrimsSheet(trim.pattern().value().decal())));
    }

    public static VanillaPackResources vanillaData()
    {
        return ServerPacksSource.createVanillaPackSource();
    }
}
