package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.film.pov.PovClientText;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/** Stateless chat presentation; rich component click/hover events are never dispatched. */
public final class PovChatRenderer
{
    public static void draw(DrawContext context, PovChatClip clip, float tick)
    {
        boolean focused = clip.focused.interpolate(tick, false);
        PovChatHistoryRenderer.draw(context, clip, tick, focused);
        if (focused)
        {
            input(context, clip, tick);
        }
    }

    private static void input(DrawContext context, PovChatClip clip, float tick)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        String text = clip.input.interpolate(tick, "");
        int cursor = Math.max(0, Math.min(text.length(), clip.cursor.interpolate(tick, text.length())));
        int selection = Math.max(0, Math.min(text.length(), clip.selection.interpolate(tick, cursor)));
        int width = clip.layout.nativeWidth - 8;
        int start = 0;
        while (start < cursor && client.textRenderer.getWidth(text.substring(start, cursor)) > width - 6)
        {
            start = text.offsetByCodePoints(start, 1);
        }
        String visible = client.textRenderer.trimToWidth(text.substring(start), width);
        int y = clip.layout.nativeHeight - 15;
        context.fill(0, y - 3, clip.layout.nativeWidth, y + 12, (int) (client.options.getTextBackgroundOpacity().getValue() * 255D) << 24);
        int left = Math.max(start, Math.min(cursor, selection));
        int right = Math.min(start + visible.length(), Math.max(cursor, selection));
        if (left < right)
        {
            context.fill(2 + client.textRenderer.getWidth(text.substring(start, left)), y - 1,
                2 + client.textRenderer.getWidth(text.substring(start, right)), y + 9, 0xFF3355AA);
        }
        PovText formatted = clip.formattedInput.interpolate(tick, PovText.empty());
        Text content = formatted.plain().equals(text) ? PovClientText.resolve(formatted) : Text.literal(text);
        context.drawText(client.textRenderer, PovClientText.slice(content, start, start + visible.length()), 2, y, 0xFFFFFFFF, true);
        if ((int) Math.floor(tick / 6F) % 2 == 0)
        {
            int x = 2 + client.textRenderer.getWidth(text.substring(start, cursor));
            context.fill(x, y - 1, x + 1, y + 9, 0xFFFFFFFF);
        }
        PovChatAssistanceRenderer.draw(context, clip, tick, text, start, visible.length(), y);
    }

    private PovChatRenderer()
    {}
}
