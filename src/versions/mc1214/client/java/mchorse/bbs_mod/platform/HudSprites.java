package mchorse.bbs_mod.platform;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/** Draws the pictures of the HUD of the game, which are sprites since 1.20.2. */
public final class HudSprites
{
    /** How tall the frame of the slot in the hand is. */
    public static final int HOTBAR_SELECTION_HEIGHT = 23;

    private HudSprites()
    {}

    public static void hud(GuiGraphicsExtractor context, String name, int x, int y, int width, int height)
    {
        context.blitSprite(RenderType::guiTextured, id("hud/" + name), x, y, width, height);
    }

    /** A part of one of 18x18. */
    public static void attackIndicator(GuiGraphicsExtractor context, int progress, int x, int y)
    {
        context.blitSprite(RenderType::guiTextured, id("hud/hotbar_attack_indicator_progress"), 18, 18, 0, 18 - progress, x, y, 18, progress);
    }

    /** The left part of a bar that goes over the hotbar. */
    public static void bar(GuiGraphicsExtractor context, String name, int x, int y, int width)
    {
        context.blitSprite(RenderType::guiTextured, id("hud/" + name), 182, 5, 0, 0, x, y, width, 5);
    }

    public static void bossBar(GuiGraphicsExtractor context, String name, int y, int width)
    {
        context.blitSprite(RenderType::guiTextured, id("boss_bar/" + name), 182, 5, 0, 0, 0, y, width, 5);
    }

    public static void crosshair(GuiGraphicsExtractor context)
    {
        context.blitSprite(RenderType::guiTextured, id("hud/crosshair"), 0, 0, 15, 15);
    }

    public static void effectBackground(GuiGraphicsExtractor context, boolean ambient, int x, int y)
    {
        context.blitSprite(RenderType::guiTextured, id(ambient ? "hud/effect_background_ambient" : "hud/effect_background"), x, y, 24, 24);
    }

    public static void toast(GuiGraphicsExtractor context, String type, int width, int height)
    {
        context.blitSprite(RenderType::guiTextured, id("toast/" + type), 0, 0, width, height);
    }

    /** A slot of the menu that changes the game mode, or the frame of the chosen one. */
    public static void gameMode(GuiGraphicsExtractor context, boolean selection, int x, int y)
    {
        context.blitSprite(RenderType::guiTextured, id(selection ? "gamemode_switcher/selection" : "gamemode_switcher/slot"), x, y, 26, 26);
    }

    private static Identifier id(String path)
    {
        return Ids.of("minecraft", path);
    }
}
