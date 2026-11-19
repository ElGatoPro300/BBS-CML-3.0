package mchorse.bbs_mod.film.pov.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.GameModeSelectionScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

/** Inert presentation: vanilla's selector render checks F3 and can send a game-mode command. */
public final class PovGuiModeScreen extends Screen
{
    private static final Identifier BACKGROUND = Identifier.ofVanilla("textures/gui/container/gamemode_switcher.png");
    private static final Identifier SLOT = Identifier.ofVanilla("gamemode_switcher/slot");
    private static final Identifier SELECTION = Identifier.ofVanilla("gamemode_switcher/selection");
    private int selected;

    public PovGuiModeScreen()
    {
        super(Text.empty());
    }

    public void setSelected(int selected)
    {
        this.selected = Math.max(0, Math.min(3, selected));
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta)
    {
        GameModeSelectionScreen.GameModeSelection[] modes = GameModeSelectionScreen.GameModeSelection.values();
        context.drawTexture(net.minecraft.client.render.RenderLayer::getGuiTextured, BACKGROUND, this.width / 2 - 62, this.height / 2 - 58, 0F, 0F, 125, 75, 128, 128);
        context.drawCenteredTextWithShadow(this.textRenderer, modes[this.selected].getText(), this.width / 2, this.height / 2 - 51, 0xFFFFFF);
        Text footer = Text.translatable("debug.gamemodes.select_next", Text.translatable("debug.gamemodes.press_f4").formatted(Formatting.AQUA));
        context.drawCenteredTextWithShadow(this.textRenderer, footer, this.width / 2, this.height / 2 + 5, 0xFFFFFF);
        for (int i = 0; i < modes.length; i++)
        {
            int x = this.width / 2 - 59 + i * 31;
            int y = this.height / 2 - 31;
            context.drawGuiTexture(net.minecraft.client.render.RenderLayer::getGuiTextured, SLOT, x, y, 26, 26);
            modes[i].renderIcon(context, x + 5, y + 5);
            if (i == this.selected)
            {
                context.drawGuiTexture(net.minecraft.client.render.RenderLayer::getGuiTextured, SELECTION, x, y, 26, 26);
            }
        }
    }
}
