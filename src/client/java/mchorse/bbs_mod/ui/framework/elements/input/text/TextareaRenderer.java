package mchorse.bbs_mod.ui.framework.elements.input.text;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.text.utils.Cursor;
import mchorse.bbs_mod.ui.framework.elements.input.text.utils.TextLine;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.colors.Colors;

import org.joml.Vector2d;

/**
 * Renders selection highlights, wrapped/unwrapped text lines, and the blinking cursor
 * for {@link UITextarea}.
 */
final class TextareaRenderer <T extends TextLine>
{
    private final UITextarea<T> area;

    TextareaRenderer(UITextarea<T> area)
    {
        this.area = area;
    }

    void renderContent(UIContext context, boolean focused)
    {
        context.batcher.clip(this.area.area, context);

        int x = this.area.area.x + this.area.padding;
        int y = this.area.area.y + this.area.padding;

        boolean renderCursor = false;
        int cx = -1;
        int cy = -1;

        FontRenderer font = this.area.getFont();
        Cursor min = this.area.getMin();
        Cursor max = this.area.getMax();

        if (this.area.isSelected())
        {
            this.renderSelectionBar(font, context, x, y, min, max);
        }

        context.batcher.flush();

        for (int i = 0, ci = this.area.text.size(); i < ci; i++)
        {
            T textLine = this.area.text.get(i);
            String line = textLine.text;
            int newX = x - (int) this.area.horizontal.getScroll() + this.area.getShiftX();
            int newY = y - (int) this.area.vertical.getScroll();

            if (newY > this.area.area.ey())
            {
                break;
            }

            if (this.area.cursor.line == i && focused)
            {
                renderCursor = true;
            }

            int lines = textLine.getLines() - 1;

            if (newY + font.getHeight() + lines * this.area.lineHeight >= this.area.area.y)
            {
                int cursorW = 0;

                if (renderCursor)
                {
                    cursorW = line.isEmpty() ? 0 : font.getWidth(this.area.cursor.start(line));
                }

                if (textLine.wrappedLines == null)
                {
                    if (renderCursor && cx < 0)
                    {
                        cx = newX + cursorW;
                        cy = newY;
                    }

                    this.area.renderTextLine(context, line, i, 0, newX, newY);
                }
                else
                {
                    int wrappedW = 0;

                    for (int j = 0, cj = textLine.wrappedLines.size(); j < cj; j++)
                    {
                        String wrappedLine = textLine.wrappedLines.get(j);
                        int lineW = font.getWidth(wrappedLine);
                        int lineY = newY + j * this.area.lineHeight;

                        if (renderCursor && cx < 0 && cursorW >= wrappedW && cursorW <= wrappedW + lineW)
                        {
                            cx = newX + cursorW - wrappedW;
                            cy = lineY;
                        }

                        this.area.renderTextLine(context, wrappedLine, i, j, newX, lineY);
                        wrappedW += lineW;
                    }
                }
            }

            y += textLine.getLines() * this.area.lineHeight;
        }

        if (renderCursor)
        {
            float a = (float) Math.sin(context.getTickTransition() / 2D);
            int c = Colors.setA(Colors.WHITE, a * 0.5F + 0.5F);

            context.batcher.box(cx, cy - 1, cx + 1, cy + font.getHeight() + 1, c);
            context.composition.place(cx, cy);
        }

        this.area.horizontal.renderScrollbar(context.batcher);
        this.area.vertical.renderScrollbar(context.batcher);

        this.area.renderForeground(font, context);

        context.batcher.unclip(context);
    }

    private void renderSelectionBar(FontRenderer font, UIContext context, int x, int y, Cursor min, Cursor max)
    {
        Vector2d minPos = this.area.getCursorPosition(font, min);
        Vector2d maxPos = this.area.getCursorPosition(font, max);

        this.renderSelectionArea(font, context, x + (int) minPos.x, y + (int) minPos.y, x + (int) maxPos.x, y + (int) maxPos.y);
    }

    private void renderSelectionArea(FontRenderer font, UIContext context, int x1, int y1, int x2, int y2)
    {
        final int selectionPad = 2;
        int color = Colors.A50 | BBSSettings.primaryColor.get();

        boolean middle = y2 > y1 + this.area.lineHeight;
        boolean bottom = y2 > y1;

        int endX = bottom || middle ? this.area.area.ex() : x2 + selectionPad;
        int endY = bottom && !middle ? y2 : y1 + font.getHeight();

        if (!bottom && !middle)
        {
            endY += selectionPad;
        }

        context.batcher.box(x1 - selectionPad, y1 - selectionPad, endX, endY, color);

        if (middle)
        {
            context.batcher.box(this.area.area.x, y1 + font.getHeight(), this.area.area.ex(), y2, color);
        }

        if (bottom)
        {
            context.batcher.box(this.area.area.x, y2, x2 + selectionPad, y2 + font.getHeight() + selectionPad, color);
        }
    }
}
