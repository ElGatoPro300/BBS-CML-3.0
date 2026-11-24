package mchorse.bbs_mod.ui.framework.elements.input.text;

import mchorse.bbs_mod.ui.framework.elements.input.text.utils.Cursor;
import mchorse.bbs_mod.ui.framework.elements.input.text.utils.TextLine;
import mchorse.bbs_mod.ui.utils.StringGroupMatcher;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.Pair;

import java.util.List;
import java.util.StringJoiner;

/**
 * Text buffer mutations, word-group selection, and cursor movement for {@link UITextarea}.
 */
final class TextareaDocumentOps <T extends TextLine>
{
    private final UITextarea<T> area;

    TextareaDocumentOps(UITextarea<T> area)
    {
        this.area = area;
    }

    String getText(Cursor a, Cursor b)
    {
        StringJoiner joiner = new StringJoiner("\n");
        Cursor min = a.isThisLessTo(b) ? a : b;
        Cursor max = a.isThisLessTo(b) ? b : a;
        List<T> text = this.area.text;

        for (int i = min.line; i <= Math.min(max.line, text.size() - 1); i++)
        {
            String line = text.get(i).text;

            if (i == min.line && i == max.line)
            {
                joiner.add(line.substring(min.getOffset(line), max.getOffset(line)));
            }
            else if (i == min.line)
            {
                joiner.add(min.end(line));
            }
            else if (i == max.line)
            {
                joiner.add(max.start(line));
            }
            else
            {
                joiner.add(line);
            }
        }

        return joiner.toString();
    }

    boolean selectGroup(int direction, boolean select)
    {
        Pair<Cursor, Cursor> group = this.findGroup(direction, this.area.cursor);

        if (group == null)
        {
            return false;
        }

        Cursor min = group.a;
        Cursor max = group.b;

        if (select)
        {
            if (direction == 0)
            {
                this.area.cursor.offset = max.offset;
                this.area.selection.set(this.area.cursor.line, min.offset);
            }
            else
            {
                if (!this.area.isSelected())
                {
                    this.area.selection.copy(this.area.cursor);
                }

                this.area.cursor.offset = direction < 0 ? min.offset : max.offset;
            }
        }
        else
        {
            this.area.deselect();
            this.area.cursor.offset = direction < 0 ? min.offset : max.offset;
        }

        return true;
    }

    int measureGroup(int direction, Cursor cursor)
    {
        if (direction == 0)
        {
            return 0;
        }

        Pair<Cursor, Cursor> group = this.findGroup(direction, cursor);

        if (group == null)
        {
            return 0;
        }

        Cursor other = direction < 0 ? group.a : group.b;

        return other.offset - cursor.offset;
    }

    Pair<Cursor, Cursor> findGroup(int direction, Cursor cursor)
    {
        StringGroupMatcher matcher = new StringGroupMatcher();
        Pair<Integer, Integer> group = matcher.findGroup(direction, this.area.text.get(cursor.line).text, cursor.offset);

        if (group == null)
        {
            return null;
        }

        return new Pair<>(new Cursor(cursor.line, group.a), new Cursor(cursor.line, group.b));
    }

    boolean selectTextful(String text, boolean reverse)
    {
        this.area.deselect();

        List<String> splits = UITextarea.splitNewlineString(text);

        this.area.selection.copy(this.area.cursor);

        for (int i = 0; i < splits.size(); i++)
        {
            String line = this.area.text.get(this.area.selection.line).text;
            int l = splits.get(reverse ? splits.size() - (i + 1) : i).length();

            this.area.selection.offset += (reverse ? -l : l);

            if (i < splits.size() - 1)
            {
                if (reverse && this.area.selection.offset < 0)
                {
                    return false;
                }
                else if (!reverse && this.area.selection.offset + l < line.length())
                {
                    return false;
                }

                this.area.selection.line += reverse ? -1 : 1;
                this.area.selection.offset = reverse ? this.area.text.get(this.area.selection.line).text.length() : 0;
            }
        }

        return true;
    }

    void writeNewLine()
    {
        if (!this.area.hasLine(this.area.cursor.line))
        {
            return;
        }

        String line = this.area.text.get(this.area.cursor.line).text;

        if (this.area.cursor.offset == 0 || line.isEmpty())
        {
            this.area.text.add(this.area.cursor.line, this.area.createTextLine(""));
        }
        else if (this.area.cursor.offset >= line.length())
        {
            this.area.text.add(this.area.cursor.line + 1, this.area.createTextLine(""));
        }
        else
        {
            this.area.text.get(this.area.cursor.line).set(this.area.cursor.start(line));
            this.area.text.add(this.area.cursor.line + 1, this.area.createTextLine(this.area.cursor.end(line)));
            this.area.moveCursorToLineStart();
        }

        this.area.changedLineAfter(this.area.cursor.line);

        this.area.cursor.line += 1;
        this.area.cursor.offset = 0;
    }

    void writeCharacter(String character)
    {
        if (this.area.hasLine(this.area.cursor.line))
        {
            String line = this.area.text.get(this.area.cursor.line).text;
            int index = this.area.cursor.offset;

            if (index >= line.length())
            {
                line += character;
            }
            else if (index == 0)
            {
                line = character + line;
            }
            else
            {
                line = this.area.cursor.start(line) + character + this.area.cursor.end(line);
            }

            this.area.text.get(this.area.cursor.line).set(line);
            this.area.changedLine(this.area.cursor.line);
        }
    }

    void writeString(String string)
    {
        List<String> splits = UITextarea.splitNewlineString(string);
        int size = splits.size();

        if (size == 1)
        {
            this.area.writeCharacter(string);
            this.area.cursor.offset += string.length();
        }
        else
        {
            int line = this.area.cursor.line;
            String remainder = this.area.cursor.end(this.area.text.get(line).text);

            this.area.text.get(line).set(this.area.cursor.start(this.area.text.get(line).text));

            for (int i = 0; i < size; i++)
            {
                if (i != 0 && i <= size - 1)
                {
                    this.area.cursor.line += 1;

                    this.area.moveCursorToLineStart();
                    this.area.text.add(this.area.cursor.line, this.area.createTextLine(""));
                }

                this.area.writeCharacter(splits.get(i));
            }

            this.area.cursor.offset = splits.get(size - 1).length();
            this.area.writeCharacter(remainder);
            this.area.changedLineAfter(line);
        }
    }

    String deleteCharacter()
    {
        if (this.area.hasLine(this.area.cursor.line))
        {
            String line = this.area.text.get(this.area.cursor.line).text;
            int index = Math.min(this.area.cursor.offset, line.length());

            if (line.isEmpty())
            {
                if (this.area.cursor.line > 0)
                {
                    this.area.text.remove(this.area.cursor.line);

                    this.area.cursor.line -= 1;

                    this.area.moveCursorToLineEnd();
                    this.area.changedLineAfter(this.area.cursor.line);

                    return "\n";
                }
            }
            else if (index >= line.length())
            {
                String deleted = line.substring(line.length() - 1);

                line = line.substring(0, line.length() - 1);
                this.area.text.get(this.area.cursor.line).set(line);
                this.area.moveCursorToLineEnd();

                this.area.changedLine(this.area.cursor.line);

                return deleted;
            }
            else if (index == 0)
            {
                if (this.area.cursor.line > 0)
                {
                    String text = this.area.text.remove(this.area.cursor.line).text;

                    this.area.cursor.line -= 1;

                    this.area.moveCursorToLineEnd();
                    this.area.text.get(this.area.cursor.line).text = this.area.text.get(this.area.cursor.line).text + text;
                    this.area.changedLineAfter(this.area.cursor.line);

                    return "\n";
                }
            }
            else
            {
                String deleted = line.substring(this.area.cursor.getOffset(line, -1), this.area.cursor.getOffset(line));

                line = this.area.cursor.start(line, -1) + this.area.cursor.end(line);
                this.area.text.get(this.area.cursor.line).text = line;
                this.area.moveCursor(-1, 0);
                this.area.changedLine(this.area.cursor.line);

                return deleted;
            }
        }

        return "";
    }

    void deleteSelection()
    {
        if (!this.area.isSelected())
        {
            return;
        }

        Cursor min = this.area.getMin();
        Cursor max = this.area.getMax();

        if (min.line == max.line)
        {
            String line = this.area.text.get(min.line).text;

            if (min.offset <= 0 && max.offset >= line.length())
            {
                this.area.text.get(min.line).set("");
            }
            else
            {
                this.area.text.get(min.line).set(min.start(line) + max.end(line));
            }
        }
        else
        {
            String end = "";

            for (int i = max.line; i >= min.line; i--)
            {
                String line = this.area.text.get(i).text;

                if (i == max.line)
                {
                    end = max.end(line);
                    this.area.text.remove(i);
                }
                else if (i == min.line)
                {
                    this.area.text.get(i).set(min.start(line) + end);
                }
                else
                {
                    this.area.text.remove(i);
                }
            }
        }

        this.area.changedLineAfter(min.line);
        this.area.cursor.copy(min);
        this.area.deselect();
    }

    void moveCursor(int x, int y, boolean jumpLine)
    {
        if (!this.area.hasLine(this.area.cursor.line))
        {
            return;
        }

        String line = this.area.text.get(this.area.cursor.line).text;

        if (x != 0)
        {
            int nx = this.area.cursor.offset + (x > 0 ? 1 : -1);

            if (nx < 0)
            {
                if (jumpLine)
                {
                    if (this.area.hasLine(this.area.cursor.line - 1))
                    {
                        this.area.cursor.line -= 1;
                        this.area.moveCursorToLineEnd();
                    }
                }
                else
                {
                    this.area.moveCursorToLineStart();
                }
            }
            else if (nx > line.length())
            {
                if (jumpLine)
                {
                    if (this.area.hasLine(this.area.cursor.line + 1))
                    {
                        this.area.cursor.line += 1;
                        this.area.moveCursorToLineStart();
                    }
                }
                else
                {
                    this.area.moveCursorToLineEnd();
                }
            }
            else
            {
                this.area.cursor.offset = nx;
            }
        }

        if (y != 0)
        {
            int ny = this.area.cursor.line + (y > 0 ? 1 : -1);

            if (this.area.hasLine(ny))
            {
                this.area.cursor.line = ny;
                this.area.cursor.offset = MathUtils.clamp(this.area.cursor.offset, 0, this.area.text.get(this.area.cursor.line).text.length());
            }
        }
    }
}
