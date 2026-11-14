package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.film.pov.PovClientText;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatSuggestions;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.OrderedText;
import net.minecraft.util.Language;

import java.util.List;

/** Film-time command completion presentation, independent of the live chat screen and dispatcher. */
public final class PovChatAssistanceRenderer
{
    public static void draw(DrawContext context, PovChatClip clip, float tick, String input, int first, int visible, int inputY)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        PovChatSuggestions sample = clip.suggestions.interpolate(tick, PovChatSuggestions.empty());
        int width = clip.layout.nativeWidth - 4;
        if (first + visible == input.length() && !sample.suffix().isEmpty())
        {
            int x = 2 + client.textRenderer.getWidth(input.substring(first));
            context.drawText(client.textRenderer, client.textRenderer.trimToWidth(sample.suffix(), Math.max(0, width - x)), x, inputY, 0xFF808080, true);
        }
        if (sample.entries().isEmpty())
        {
            int y = inputY - 16;
            for (PovText message : sample.messages())
            {
                if (y < 0) break;
                context.fill(1, y - 1, width, y + 11, 0xD0000000);
                context.drawText(client.textRenderer, Language.getInstance().reorder(client.textRenderer.trimToWidth(PovClientText.resolve(message), width - 4)), 2, y, 0xFFFFFFFF, true);
                y -= 12;
            }
            return;
        }
        int offset = Math.max(0, Math.min(sample.entries().size() - 1, sample.offset()));
        int count = Math.min(Math.min(10, sample.entries().size() - offset), Math.max(0, (inputY - 4) / 12));
        int popupWidth = 1;
        for (int i = 0; i < count; i++) popupWidth = Math.max(popupWidth, client.textRenderer.getWidth(sample.entries().get(offset + i).text()) + 4);
        popupWidth = Math.min(width, popupWidth);
        int range = Math.max(first, Math.min(input.length(), sample.start()));
        int x = Math.min(width - popupWidth, 2 + client.textRenderer.getWidth(input.substring(first, range)));
        int y = inputY - 4 - count * 12;
        for (int i = 0; i < count; i++)
        {
            int row = offset + i;
            context.fill(x, y + i * 12, x + popupWidth, y + (i + 1) * 12, 0xD0000000);
            context.drawText(client.textRenderer, client.textRenderer.trimToWidth(sample.entries().get(row).text(), popupWidth - 2),
                x + 1, y + i * 12 + 2, row == sample.selected() ? 0xFFFFFF00 : 0xFFAAAAAA, true);
        }
        if (offset > 0) indicator(context, x, y - 1, popupWidth);
        if (offset + count < sample.entries().size()) indicator(context, x, y + count * 12, popupWidth);
        if (sample.hovered() >= offset && sample.hovered() < offset + count)
        {
            PovText tooltip = sample.entries().get(sample.hovered()).tooltip();
            if (!tooltip.plain().isEmpty()) tooltip(context, tooltip, x, y, popupWidth, width);
        }
    }

    private static void indicator(DrawContext context, int x, int y, int width)
    {
        for (int i = 0; i < width; i += 2) context.fill(x + i, y, x + i + 1, y + 1, 0xFFFFFFFF);
    }

    private static void tooltip(DrawContext context, PovText tooltip, int x, int y, int popupWidth, int width)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        int cardWidth = Math.min(140, width);
        List<OrderedText> lines = client.textRenderer.wrapLines(PovClientText.resolve(tooltip), cardWidth - 8);
        int count = Math.min(10, lines.size());
        int left = Math.max(0, Math.min(width - cardWidth, x + popupWidth + 4));
        int top = Math.max(0, y - count * 10 - 6);
        context.fill(left, top, left + cardWidth, top + count * 10 + 6, 0xF0100010);
        for (int i = 0; i < count; i++) context.drawText(client.textRenderer, lines.get(i), left + 4, top + 3 + i * 10, 0xFFFFFFFF, true);
    }

    private PovChatAssistanceRenderer()
    {}
}
