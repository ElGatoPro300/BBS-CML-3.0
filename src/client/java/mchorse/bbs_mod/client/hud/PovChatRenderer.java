package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.film.replays.pov.actions.PovChatClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatHistory;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.List;

/** Stateless chat presentation; rich component click/hover events are never dispatched. */
public final class PovChatRenderer
{
    public static void draw(DrawContext context, PovChatClip clip, float tick)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        boolean focused = clip.focused.interpolate(tick, false);
        PovChatHistory history = clip.history.interpolate(tick, new PovChatHistory(List.of()));
        int skip = Math.max(0, clip.scroll.interpolate(tick, 0));
        int y = clip.layout.nativeHeight - 24;
        int width = clip.layout.nativeWidth - 6;
        for (PovChatHistory.Line line : history.lines())
        {
            float age = tick - line.created();
            if (age < 0F || !focused && age >= 200F)
            {
                continue;
            }
            float alpha = focused ? 1F : Math.min(1F, (1F - age / 200F) * 10F);
            alpha *= alpha;
            Text text = component(client, line);
            List<OrderedText> wrapped = client.textRenderer.wrapLines(text, width);
            for (int i = wrapped.size() - 1; i >= 0; i--)
            {
                if (skip > 0)
                {
                    skip--;
                    continue;
                }
                if (y < 0)
                {
                    break;
                }
                context.fill(0, y - 1, width + 4, y + 9, (int) (alpha * 128F) << 24);
                context.drawText(client.textRenderer, wrapped.get(i), 2, y, (int) (alpha * 255F) << 24 | 0xFFFFFF, true);
                y -= 10;
            }
            if (y < 0)
            {
                break;
            }
        }
        if (focused)
        {
            input(context, clip, tick);
        }
    }

    private static Text component(MinecraftClient client, PovChatHistory.Line line)
    {
        if (!line.richText().isEmpty() && client.world != null)
        {
            try
            {
                Text text = Text.Serialization.fromJson(line.richText(), client.world.getRegistryManager());
                if (text != null)
                {
                    return text;
                }
            }
            catch (RuntimeException ignored)
            {}
        }
        return Text.literal(line.text());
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
        context.fill(0, y - 3, clip.layout.nativeWidth, y + 12, 0xB0000000);
        int left = Math.max(start, Math.min(cursor, selection));
        int right = Math.min(start + visible.length(), Math.max(cursor, selection));
        if (left < right)
        {
            context.fill(2 + client.textRenderer.getWidth(text.substring(start, left)), y - 1,
                2 + client.textRenderer.getWidth(text.substring(start, right)), y + 9, 0xFF3355AA);
        }
        context.drawText(client.textRenderer, visible, 2, y, 0xFFFFFFFF, true);
        if ((int) Math.floor(tick / 6F) % 2 == 0)
        {
            int x = 2 + client.textRenderer.getWidth(text.substring(start, cursor));
            context.fill(x, y - 1, x + 1, y + 9, 0xFFFFFFFF);
        }
    }

    private PovChatRenderer()
    {}
}
