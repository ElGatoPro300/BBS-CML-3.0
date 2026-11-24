package mchorse.bbs_mod.ui.framework.elements.input.text;

import mchorse.bbs_mod.ui.framework.elements.input.text.utils.Cursor;
import mchorse.bbs_mod.ui.framework.elements.input.text.utils.TextLine;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Vector2d;

/**
 * Wrapped and unwrapped cursor hit-testing, coordinate projection, and scroll sizing
 * for {@link UITextarea}.
 */
final class TextareaLayoutAndCursor <T extends TextLine>
{
    private final UITextarea<T> area;

    TextareaLayoutAndCursor(UITextarea<T> area)
    {
        this.area = area;
    }

    void moveCursorTo(FontRenderer font, Cursor cursor, int x, int y)
    {
        x -= this.area.area.x + this.area.padding;
        y -= this.area.area.y + this.area.padding;

        x += this.area.horizontal.getScroll() - this.area.getShiftX();
        y += this.area.vertical.getScroll();

        if (this.area.wrapping)
        {
            this.moveToCursorWrapped(font, cursor, x, y);
        }
        else
        {
            this.moveCursorToUnwrapped(font, cursor, x, y);
        }
    }

    void moveViewportToCursor()
    {
        if (!this.area.hasLine(this.area.cursor.line))
        {
            return;
        }

        Vector2d pos = this.area.getCursorPosition(this.area.getFont(), this.area.cursor);

        pos.x += this.area.horizontal.getScroll();
        pos.y += this.area.vertical.getScroll();

        int w = 4;
        int h = this.area.lineHeight;

        this.area.horizontal.scrollIntoView((int) pos.x, w + this.area.padding * 2, this.area.getShiftX());
        this.area.vertical.scrollIntoView((int) pos.y, h + this.area.padding * 2, this.area.getShiftX());
    }

    void recalculateSizes()
    {
        int w = 0;
        int h = 0;

        for (T textLine : this.area.text)
        {
            if (!this.area.wrapping)
            {
                w = Math.max(this.area.getFont().getWidth(textLine.text), w);
            }

            h += textLine.getLines() * this.area.lineHeight;
        }

        int offset = this.area.getShiftX();

        this.area.horizontal.area.copy(this.area.area);
        this.area.horizontal.area.x += offset;
        this.area.horizontal.area.w -= offset;
        this.area.horizontal.scrollSize = this.area.wrapping ? w : this.area.getHorizontalSize(w);

        this.area.vertical.scrollSize = h - (this.area.lineHeight - this.area.getFont().getHeight()) + this.area.padding * 2;
    }

    Vector2d getCursorPosition(FontRenderer font, Cursor cursor)
    {
        Vector2d pos = new Vector2d();

        if (this.area.wrapping)
        {
            this.getCursorPositionWrapped(font, cursor, pos);
        }
        else
        {
            String line = this.area.text.get(cursor.line).text;

            pos.x = font.getWidth(cursor.start(line));
            pos.y = cursor.line * this.area.lineHeight;
        }

        pos.x = pos.x - this.area.horizontal.getScroll() + this.area.getShiftX();
        pos.y = pos.y - this.area.vertical.getScroll();

        return pos;
    }

    private void moveToCursorWrapped(FontRenderer font, Cursor cursor, int x, int y)
    {
        if (this.area.text.isEmpty())
        {
            return;
        }

        T current = null;
        int line = y < 0 ? 0 : y / this.area.lineHeight;
        int l = 0;
        int s = 0;

        for (int i = 0, c = this.area.text.size(); i < c; i++)
        {
            T textLine = this.area.text.get(i);

            if (line >= l && line < l + textLine.getLines())
            {
                current = textLine;
                cursor.line = i;
                s = line - l;

                break;
            }

            l += textLine.getLines();
        }

        if (current == null)
        {
            current = this.area.text.get(this.area.text.size() - 1);
            cursor.line = this.area.text.size() - 1;
            s = current.getLines() - 1;
        }

        cursor.offset = 0;

        String lineText = current.text;

        if (current.wrappedLines != null)
        {
            for (int i = 0; i < s; i++)
            {
                cursor.offset += current.wrappedLines.get(i).length();
            }

            lineText = current.wrappedLines.get(s);
        }

        int w = 0;

        if (x > font.getWidth(lineText))
        {
            cursor.offset += lineText.length();

            return;
        }
        else if (x < 0)
        {
            return;
        }

        int i = 0;

        while (x > w)
        {
            w = font.getWidth(lineText.substring(0, i));

            cursor.offset += 1;
            i += 1;
        }

        if (cursor.offset > 0)
        {
            cursor.offset -= 2;
        }
    }

    private void moveCursorToUnwrapped(FontRenderer font, Cursor cursor, int x, int y)
    {
        cursor.line = MathUtils.clamp(y / this.area.lineHeight, 0, this.area.text.size() - 1);

        String line = this.area.text.get(cursor.line).text;
        int w = font.getWidth(line);

        if (x <= 0)
        {
            this.area.moveCursorToLineStart();
        }
        else if (x > w)
        {
            this.area.moveCursorToLineEnd();
        }
        else
        {
            cursor.offset = 0;
            w = font.getWidth(cursor.start(line));

            while (x > w)
            {
                w = font.getWidth(cursor.start(line, 1));

                cursor.offset += 1;
            }

            if (cursor.offset > 0)
            {
                cursor.offset -= 1;
            }
        }
    }

    private void getCursorPositionWrapped(FontRenderer font, Cursor cursor, Vector2d pos)
    {
        int lines = 0;
        int offset = 0;

        for (int i = 0, c = this.area.text.size(); i < c; i++)
        {
            T textLine = this.area.text.get(i);
            int textLines = textLine.getLines();

            if (i == cursor.line)
            {
                if (textLine.wrappedLines == null)
                {
                    offset = font.getWidth(cursor.start(textLine.text));
                }
                else
                {
                    int textOffset = 0;

                    for (int j = 0; j < textLine.wrappedLines.size(); j++)
                    {
                        String wrappedLine = textLine.wrappedLines.get(j);

                        if (cursor.offset >= textOffset && cursor.offset < textOffset + wrappedLine.length())
                        {
                            offset = font.getWidth(wrappedLine.substring(0, cursor.offset - textOffset));

                            break;
                        }

                        lines += 1;
                        textOffset += wrappedLine.length();
                    }

                    if (cursor.offset >= textLine.text.length())
                    {
                        lines -= 1;
                        offset = font.getWidth(textLine.wrappedLines.get(textLine.wrappedLines.size() - 1));
                    }
                }

                break;
            }

            lines += textLines;
        }

        pos.x = offset;
        pos.y = lines * this.area.lineHeight;
    }
}
