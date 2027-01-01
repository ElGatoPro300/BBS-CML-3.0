package mchorse.bbs_mod.platform;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/** Draws the pictures of the HUD of the game, which are in its atlases in this version. */
public final class HudSprites
{
    private static final Identifier ICONS = new Identifier("minecraft", "textures/gui/icons.png");
    private static final Identifier WIDGETS = new Identifier("minecraft", "textures/gui/widgets.png");
    private static final Identifier BARS = new Identifier("minecraft", "textures/gui/bars.png");

    /** How tall the frame of the slot in the hand is. */
    public static final int HOTBAR_SELECTION_HEIGHT = 22;

    private HudSprites()
    {}

    public static void hud(GuiGraphicsExtractor context, String name, int x, int y, int width, int height)
    {
        hud(context, name, 0, 0, x, y, width, height);
    }

    private static void hud(GuiGraphicsExtractor context, String name, int offsetX, int offsetY, int x, int y, int width, int height)
    {
        Region region = region(name);
        draw(context, region, offsetX, offsetY, x, y, width, height);
    }

    /** A part of one of 18x18. */
    public static void attackIndicator(GuiGraphicsExtractor context, int progress, int x, int y)
    {
        hud(context, "hotbar_attack_indicator_progress", 0, 18 - progress, x, y, 18, progress);
    }

    /** The left part of a bar that goes over the hotbar. */
    public static void bar(GuiGraphicsExtractor context, String name, int x, int y, int width)
    {
        hud(context, name, x, y, width, 5);
    }

    public static void bossBar(GuiGraphicsExtractor context, String name, int y, int width)
    {
        String base = name.replace("_background", "").replace("_progress", "");
        int row = switch (base)
        {
            case "pink" -> 0;
            case "blue" -> 10;
            case "red" -> 20;
            case "green" -> 30;
            case "yellow" -> 40;
            case "purple" -> 50;
            case "white" -> 60;
            case "notched_6" -> 80;
            case "notched_10" -> 90;
            case "notched_12" -> 100;
            case "notched_20" -> 110;
            default -> throw new IllegalArgumentException(name);
        };
        draw(context, new Region(BARS, 0, row + (name.endsWith("_progress") ? 5 : 0), 182, 5), 0, 0, 0, y, width, 5);
    }

    public static void crosshair(GuiGraphicsExtractor context)
    {
        context.blit(ICONS, 0, 0, 0, 0, 15, 15);
    }

    public static void effectBackground(GuiGraphicsExtractor context, boolean ambient, int x, int y)
    {
        context.blit(new Identifier("textures/gui/container/inventory.png"), x, y, ambient ? 165 : 141, 166, 24, 24);
    }

    public static void toast(GuiGraphicsExtractor context, String type, int width, int height)
    {
        int v = "advancement".equals(type) ? 0 : "recipe".equals(type) ? 32 : "system".equals(type) ? 64 : 96;

        context.blit(new Identifier("textures/gui/toasts.png"), 0, 0, 0, v, width, height);
    }

    /** A slot of the menu that changes the game mode, or the frame of the chosen one. */
    public static void gameMode(GuiGraphicsExtractor context, boolean selection, int x, int y)
    {
        context.blit(new Identifier("textures/gui/container/gamemode_switcher.png"), x, y, selection ? 26 : 0, 75, 26, 26, 128, 128);
    }

    private static Region region(String name)
    {
        if (name.startsWith("heart/"))
        {
            return heart(name.substring(6));
        }
        return switch (name)
        {
            case "hotbar" -> new Region(WIDGETS, 0, 0, 182, 22);
            case "hotbar_selection" -> new Region(WIDGETS, 0, 22, 24, 22);
            case "hotbar_offhand_left" -> new Region(WIDGETS, 24, 22, 29, 24);
            case "hotbar_offhand_right" -> new Region(WIDGETS, 53, 22, 29, 24);
            case "hotbar_attack_indicator_background" -> new Region(ICONS, 0, 94, 18, 18);
            case "hotbar_attack_indicator_progress" -> new Region(ICONS, 18, 94, 18, 18);
            case "experience_bar_background" -> new Region(ICONS, 0, 64, 182, 5);
            case "experience_bar_progress" -> new Region(ICONS, 0, 69, 182, 5);
            case "jump_bar_background" -> new Region(ICONS, 0, 84, 182, 5);
            case "jump_bar_progress" -> new Region(ICONS, 0, 89, 182, 5);
            case "armor_empty" -> icon(16, 9);
            case "armor_half" -> icon(25, 9);
            case "armor_full" -> icon(34, 9);
            case "food_empty" -> icon(16, 27);
            case "food_half" -> icon(61, 27);
            case "food_full" -> icon(52, 27);
            case "food_empty_hunger" -> icon(133, 27);
            case "food_half_hunger" -> icon(97, 27);
            case "food_full_hunger" -> icon(88, 27);
            case "air" -> icon(16, 18);
            case "air_bursting" -> icon(25, 18);
            default -> throw new IllegalArgumentException(name);
        };
    }

    private static Region heart(String name)
    {
        if (name.startsWith("vehicle_"))
        {
            return icon(switch (name)
            {
                case "vehicle_container" -> 52;
                case "vehicle_full" -> 88;
                case "vehicle_half" -> 97;
                default -> throw new IllegalArgumentException(name);
            }, 9);
        }
        boolean blinking = name.endsWith("_blinking");
        int row = name.contains("hardcore") ? 45 : 0;
        if (name.startsWith("container"))
        {
            return icon(blinking ? 25 : 16, row);
        }
        int type = name.startsWith("poisoned_") ? 4 : name.startsWith("withered_") ? 6
            : name.startsWith("absorbing_") ? 8 : name.startsWith("frozen_") ? 9 : 2;
        int variant = name.contains("half") ? 1 : 0;
        if (blinking && type < 8)
        {
            variant += 2;
        }
        return icon(16 + (type * 2 + variant) * 9, row);
    }

    private static Region icon(int u, int v)
    {
        return new Region(ICONS, u, v, 9, 9);
    }

    private static void draw(GuiGraphicsExtractor context, Region region, int offsetX, int offsetY, int x, int y, int width, int height)
    {
        int croppedWidth = Math.min(width, region.width() - offsetX);
        int croppedHeight = Math.min(height, region.height() - offsetY);
        if (croppedWidth > 0 && croppedHeight > 0)
        {
            context.blit(region.texture(), x, y, region.u() + offsetX, region.v() + offsetY, croppedWidth, croppedHeight);
        }
    }

    private record Region(Identifier texture, int u, int v, int width, int height)
    {}
}
