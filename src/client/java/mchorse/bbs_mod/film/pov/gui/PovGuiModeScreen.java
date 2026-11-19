package mchorse.bbs_mod.film.pov.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.debug.GameModeSwitcherScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.Identifier;

/** Inert presentation: vanilla's selector render checks F3 and can send a game-mode command. */
public final class PovGuiModeScreen extends Screen
{
    private static final Identifier BACKGROUND = Identifier.withDefaultNamespace("textures/gui/container/gamemode_switcher.png");
    private static final Identifier SLOT = Identifier.withDefaultNamespace("gamemode_switcher/slot");
    private static final Identifier SELECTION = Identifier.withDefaultNamespace("gamemode_switcher/selection");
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
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta)
    {
        GameModeSwitcherScreen.GameModeIcon[] modes = GameModeSwitcherScreen.GameModeIcon.values();
        context.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, BACKGROUND, this.width / 2 - 62, this.height / 2 - 58, 0F, 0F, 125, 75, 128, 128);
        context.centeredText(this.font, modes[this.selected].name, this.width / 2, this.height / 2 - 51, 0xFFFFFF);
        Component footer = Component.translatable("debug.gamemodes.select_next", Component.translatable("debug.gamemodes.press_f4").withStyle(ChatFormatting.AQUA));
        context.centeredText(this.font, footer, this.width / 2, this.height / 2 + 5, 0xFFFFFF);
        for (int i = 0; i < modes.length; i++)
        {
            int x = this.width / 2 - 59 + i * 31;
            int y = this.height / 2 - 31;
            context.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, SLOT, x, y, 26, 26);
            modes[i].extractIcon(context, x + 5, y + 5);
            if (i == this.selected)
            {
                context.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, SELECTION, x, y, 26, 26);
            }
        }
    }
}
