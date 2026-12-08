package mchorse.bbs_mod.ui.framework.elements.input.text.highlighting;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.Collections;
import java.util.List;

/**
 * One line of text drawn in the colours of a syntax highlighter, for widgets that show a short expression in place
 * (a trackpad bound to an expression, a formula field that is not being typed in). The segments are cached until the
 * text changes, so drawing every frame costs no parse.
 */
public final class SyntaxLine
{
    private final ISyntaxHighlighter highlighter;

    private String cachedText;
    private List<TextSegment> cachedSegments = Collections.emptyList();
    private int cachedWidth;

    public SyntaxLine(ISyntaxHighlighter highlighter)
    {
        this.highlighter = highlighter;
    }

    /** The width of the whole line in pixels. */
    public int getWidth(FontRenderer font, String text)
    {
        this.update(font, text);

        return this.cachedWidth;
    }

    /** Draws the line from {@code x}, cutting it at {@code maxX}. */
    public void render(UIContext context, String text, int x, int y, int maxX)
    {
        FontRenderer font = context.batcher.getFont();
        boolean shadow = this.highlighter.getStyle().shadow;

        this.update(font, text);

        for (TextSegment segment : this.cachedSegments)
        {
            if (x >= maxX)
            {
                break;
            }

            int color = segment.color | Colors.A100;

            if (x + segment.width <= maxX)
            {
                context.batcher.text(segment.text, x, y, color, shadow);
                x += segment.width;
            }
            else
            {
                context.batcher.text(font.limitToWidth(segment.text, maxX - x), x, y, color, shadow);

                break;
            }
        }
    }

    private void update(FontRenderer font, String text)
    {
        if (text.equals(this.cachedText))
        {
            return;
        }

        this.cachedText = text;
        this.cachedSegments = this.highlighter.parse(font, Collections.emptyList(), text, 0);
        this.cachedWidth = 0;

        for (TextSegment segment : this.cachedSegments)
        {
            segment.width = font.getWidth(segment.text);
            this.cachedWidth += segment.width;
        }
    }
}
