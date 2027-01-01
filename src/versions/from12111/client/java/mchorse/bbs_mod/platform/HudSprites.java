package mchorse.bbs_mod.platform;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** The pictures of the interface of the game. */
public final class HudSprites
{
    public static final int HOTBAR_SELECTION_HEIGHT = 23;

    private HudSprites()
    {}

    public static void hud(GuiGraphicsExtractor context, String name, int x, int y, int width, int height)
    {
        context.blitSprite(RenderPipelines.GUI_TEXTURED, id("hud/" + name), x, y, width, height, GuiDraws.tint());
    }

    public static void attackIndicator(GuiGraphicsExtractor context, int progress, int x, int y)
    {
        context.blitSprite(RenderPipelines.GUI_TEXTURED, id("hud/hotbar_attack_indicator_progress"), 18, 18, 0, 18 - progress, x, y, 18, progress);
    }

    /** A bar that is filled up to a width. */
    public static void bar(GuiGraphicsExtractor context, String name, int x, int y, int width)
    {
        context.blitSprite(RenderPipelines.GUI_TEXTURED, id("hud/" + name), 182, 5, 0, 0, x, y, width, 5);
    }

    public static void crosshair(GuiGraphicsExtractor context)
    {
        context.blitSprite(RenderPipelines.GUI_TEXTURED, id("hud/crosshair"), 0, 0, 15, 15);
    }

    public static void effectBackground(GuiGraphicsExtractor context, boolean ambient, int x, int y)
    {
        context.blitSprite(RenderPipelines.GUI_TEXTURED, id(ambient ? "hud/effect_background_ambient" : "hud/effect_background"), x, y, 24, 24);
    }

    public static void toast(GuiGraphicsExtractor context, String type, int width, int height)
    {
        context.blitSprite(RenderPipelines.GUI_TEXTURED, id("toast/" + type), 0, 0, width, height);
    }

    public static void gameMode(GuiGraphicsExtractor context, boolean selection, int x, int y)
    {
        context.blitSprite(RenderPipelines.GUI_TEXTURED, id(selection ? "gamemode_switcher/selection" : "gamemode_switcher/slot"), x, y, 26, 26);
    }

    private static Identifier id(String path)
    {
        return Identifier.withDefaultNamespace(path);
    }
}
