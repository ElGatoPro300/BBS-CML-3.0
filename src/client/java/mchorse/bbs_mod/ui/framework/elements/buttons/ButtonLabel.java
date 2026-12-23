package mchorse.bbs_mod.ui.framework.elements.buttons;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;

import java.util.List;

/**
 * The text of a button: one line when it fits, up to {@link #MAX_LINES} when it does not. What still does not fit in the lines, or in the
 * height the button has, is cut with an ellipsis.
 */
final class ButtonLabel
{
    static final int MAX_LINES = 3;

    /** The space between the text and the sides of the button. */
    private static final int PADDING = 2;
    private static final int LINE_GAP = 2;
    /** A narrower button keeps one line: its words would be split in pieces of a few letters. */
    private static final int MIN_WRAP_WIDTH = 48;

    private String text = "";
    private int width = -1;
    private List<String> lines = List.of("");

    private static int widthOf(Area area)
    {
        return area.w - PADDING * 2;
    }

    /** The lines that fit in a height, one at least. */
    private static int fitting(FontRenderer font, int height)
    {
        return Math.max(1, (height - PADDING * 2 + LINE_GAP) / (font.getHeight() + LINE_GAP));
    }

    /** The height a button of the width of the area needs to show the text. */
    int height(FontRenderer font, String text, Area area)
    {
        int count = Math.min(this.wrap(font, text, widthOf(area)).size(), MAX_LINES);

        return count * font.getHeight() + (count - 1) * LINE_GAP + PADDING * 2;
    }

    void render(UIContext context, String text, Area area, int color, boolean shadow)
    {
        FontRenderer font = context.batcher.getFont();
        int width = widthOf(area);
        List<String> lines = this.wrap(font, text, width);
        int count = Math.min(lines.size(), Math.min(fitting(font, area.h), MAX_LINES));
        int step = font.getHeight() + LINE_GAP;
        int y = area.my(count * step - LINE_GAP);

        for (int i = 0; i < count; i++)
        {
            boolean cut = i == count - 1 && count < lines.size();
            String line = cut ? font.limitToWidth(String.join(" ", lines.subList(i, lines.size())), width) : lines.get(i);

            context.batcher.text(line, area.mx(font.getWidth(line)), y, color, shadow);

            y += step;
        }
    }

    /** The lines are kept, as a button asks for them on every frame. */
    private List<String> wrap(FontRenderer font, String text, int width)
    {
        if (this.width != width || !this.text.equals(text))
        {
            boolean single = width < MIN_WRAP_WIDTH || font.getWidth(text) < width;

            this.text = text;
            this.width = width;
            this.lines = single ? List.of(text) : font.wrap(text, width);
        }

        return this.lines;
    }
}
