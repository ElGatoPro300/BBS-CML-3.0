package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.platform.GuiDraws;
import mchorse.bbs_mod.platform.HudSprites;
import mchorse.bbs_mod.platform.Ids;
import mchorse.bbs_mod.platform.InertScreen;
import mchorse.bbs_mod.platform.Screens;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.debug.GameModeSwitcherScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Inert presentation: vanilla's selector render checks F3 and can send a game-mode command. */
public final class PovGuiModeScreen extends InertScreen
{
    private static final Identifier BACKGROUND = Ids.of("minecraft", "textures/gui/container/gamemode_switcher.png");
    private int selected;

    public PovGuiModeScreen()
    {
        super(Component.empty());
    }

    public void setSelected(int selected)
    {
        this.selected = Math.max(0, Math.min(3, selected));
    }

    @Override
    protected void onDraw(GuiGraphicsExtractor context)
    {
        GameModeSwitcherScreen.GameModeIcon[] modes = GameModeSwitcherScreen.GameModeIcon.values();
        GuiDraws.picture(context, BACKGROUND, this.width / 2 - 62, this.height / 2 - 58, 0F, 0F, 125, 75, 128, 128);
        context.centeredText(this.font, Screens.modeName(modes[this.selected]), this.width / 2, this.height / 2 - 51, 0xFFFFFF);
        Component footer = Component.translatable("debug.gamemodes.select_next", Component.translatable("debug.gamemodes.press_f4").withStyle(ChatFormatting.AQUA));
        context.centeredText(this.font, footer, this.width / 2, this.height / 2 + 5, 0xFFFFFF);
        for (int i = 0; i < modes.length; i++)
        {
            int x = this.width / 2 - 59 + i * 31;
            int y = this.height / 2 - 31;
            HudSprites.gameMode(context, false, x, y);
            modes[i].extractIcon(context, x + 5, y + 5);
            if (i == this.selected)
            {
                HudSprites.gameMode(context, true, x, y);
            }
        }
    }
}
