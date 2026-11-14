package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.film.pov.PovClientText;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatHistory;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.OrderedText;

import java.util.ArrayList;
import java.util.List;

/** Wrapped source history, Minecraft chat options and a film-time scrollbar. */
public final class PovChatHistoryRenderer
{
    private record Row(OrderedText text, float alpha, int indicator)
    {}

    public static void draw(DrawContext context, PovChatClip clip, float tick, boolean focused)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        int width = Math.max(1, Math.min(clip.layout.nativeWidth - 6, (int) Math.ceil(client.options.getChatWidth().getValue() * 280D + 40D)));
        int bottom = clip.layout.nativeHeight - 40;
        double height = (focused ? client.options.getChatHeightFocused() : client.options.getChatHeightUnfocused()).getValue();
        int limit = Math.max(1, Math.min((bottom + 9) / 9, (int) Math.floor((height * 160D + 20D) / 9D)));
        float textOpacity = client.options.getChatOpacity().getValue().floatValue() * 0.9F + 0.1F;
        float background = client.options.getTextBackgroundOpacity().getValue().floatValue();
        List<Row> rows = wrap(clip, tick, focused, width);
        int count = Math.min(limit, rows.size());
        int skip = focused ? Math.max(0, Math.min(rows.size() - count, clip.scroll.interpolate(tick, 0))) : 0;
        for (int i = 0; i < count; i++)
        {
            Row row = rows.get(skip + i);
            int y = bottom - i * 9;
            context.fill(0, y - 1, width + 4, y + 8, (int) (row.alpha * background * 255F) << 24);
            if (row.indicator != -1) context.fill(0, y - 1, 2, y + 8, (int) (row.alpha * 255F) << 24 | row.indicator & 0xFFFFFF);
            context.drawText(client.textRenderer, row.text, row.indicator == -1 ? 2 : 4, y,
                (int) (row.alpha * textOpacity * 255F) << 24 | 0xFFFFFF, true);
        }
        if (focused && rows.size() > count && count > 0)
        {
            int heightPixels = count * 9;
            int thumb = Math.max(4, heightPixels * count / rows.size());
            int end = bottom + 8 - skip * heightPixels / rows.size();
            context.fill(width, end - thumb, width + 1, end, 0xFF4A4D6D);
            context.fill(width + 1, end - thumb, width + 2, end, 0xFF8D92B8);
        }
    }

    private static List<Row> wrap(PovChatClip clip, float tick, boolean focused, int width)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        PovChatHistory history = clip.history.interpolate(tick, new PovChatHistory(List.of()));
        List<Row> rows = new ArrayList<>();
        for (PovChatHistory.Line line : history.lines())
        {
            float age = tick - line.created();
            if (age < 0F || !focused && age >= 200F) continue;
            float alpha = focused ? 1F : Math.min(1F, (1F - age / 200F) * 10F);
            List<OrderedText> wrapped = client.textRenderer.wrapLines(PovClientText.resolve(line.richText(), line.text()), Math.max(1, width - 4));
            for (int i = wrapped.size() - 1; i >= 0; i--) rows.add(new Row(wrapped.get(i), alpha * alpha, line.indicatorColor()));
        }
        return rows;
    }

    private PovChatHistoryRenderer()
    {}
}
