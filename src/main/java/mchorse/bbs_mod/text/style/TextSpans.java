package mchorse.bbs_mod.text.style;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;
import java.util.function.UnaryOperator;

/** The looks of the letters of a text that differ from the rest, in order and without overlaps. It is never changed, only replaced. */
public final class TextSpans
{
    public static final TextSpans EMPTY = new TextSpans(List.of());

    private final List<TextSpan> spans;

    private TextSpans(List<TextSpan> spans)
    {
        this.spans = spans;
    }

    public static TextSpans fromData(BaseType data)
    {
        List<TextSpan> out = new ArrayList<>();
        int last = 0;

        if (data instanceof ListType list)
        {
            for (BaseType entry : list)
            {
                if (entry instanceof MapType map)
                {
                    int from = Math.max(last, map.getInt("from"));
                    TextSpan span = new TextSpan(from, map.getInt("to"), map.has("font") ? map.getString("font") : null, TextStyle.fromData(map.getMap("style"), TextStyleFields.LETTER));

                    if (!span.isEmpty())
                    {
                        out.add(span);
                        last = span.to();
                    }
                }
            }
        }

        return out.isEmpty() ? EMPTY : new TextSpans(List.copyOf(out));
    }

    public ListType toData()
    {
        ListType list = new ListType();

        for (TextSpan span : this.spans)
        {
            MapType map = new MapType();

            map.putInt("from", span.from());
            map.putInt("to", span.to());

            if (span.font() != null)
            {
                map.putString("font", span.font());
            }

            map.put("style", span.style().toData());
            list.add(map);
        }

        return list;
    }

    public boolean isEmpty()
    {
        return this.spans.isEmpty();
    }

    public List<TextSpan> getSpans()
    {
        return this.spans;
    }

    /** @return the look of a letter, or {@code null} when it has the one of the text */
    public TextSpan at(int index)
    {
        for (TextSpan span : this.spans)
        {
            if (index >= span.from() && index < span.to())
            {
                return span;
            }
        }

        return null;
    }

    public <T> TextSpans with(int from, int to, TextStyleField<T> field, T value)
    {
        return this.change(from, to, (span) -> new TextSpan(span.from(), span.to(), span.font(), span.style().copy().set(field, value)));
    }

    public TextSpans withFont(int from, int to, String font)
    {
        return this.change(from, to, (span) -> new TextSpan(span.from(), span.to(), font, span.style()));
    }

    /** Gives the letters the look of the text again. */
    public TextSpans without(int from, int to)
    {
        return this.change(from, to, (span) -> new TextSpan(span.from(), span.to(), null, new TextStyle()));
    }

    private TextSpans change(int from, int to, UnaryOperator<TextSpan> operator)
    {
        TreeSet<Integer> cuts = new TreeSet<>(List.of(from, to));
        List<TextSpan> out = new ArrayList<>();
        int last = -1;

        for (TextSpan span : this.spans)
        {
            cuts.add(span.from());
            cuts.add(span.to());
        }

        for (int cut : cuts)
        {
            if (last >= 0)
            {
                TextSpan old = this.at(last);
                TextSpan part = old == null ? new TextSpan(last, cut, null, new TextStyle()) : old.withRange(last, cut);

                add(out, last >= from && cut <= to ? operator.apply(part) : part);
            }

            last = cut;
        }

        return new TextSpans(List.copyOf(out));
    }

    private static void add(List<TextSpan> spans, TextSpan span)
    {
        TextSpan last = spans.isEmpty() ? null : spans.get(spans.size() - 1);

        if (span.isEmpty())
        {
            return;
        }

        if (last != null && last.to() == span.from() && last.looksAs(span))
        {
            spans.set(spans.size() - 1, last.withRange(last.from(), span.to()));
        }
        else
        {
            spans.add(span);
        }
    }

    /** Keeps the looks on their letters after the text was edited in one place. What is written after a letter takes its look. */
    public TextSpans edit(String before, String after)
    {
        if (this.isEmpty() || before.equals(after))
        {
            return this;
        }

        int shortest = Math.min(before.length(), after.length());
        int start = 0;
        int end = 0;

        while (start < shortest && before.charAt(start) == after.charAt(start))
        {
            start += 1;
        }

        while (end < shortest - start && before.charAt(before.length() - 1 - end) == after.charAt(after.length() - 1 - end))
        {
            end += 1;
        }

        int oldEnd = before.length() - end;
        int newEnd = after.length() - end;
        List<TextSpan> out = new ArrayList<>();

        for (TextSpan span : this.spans)
        {
            int from = span.from() < start || span.from() == start && (oldEnd > start || start == 0) ? span.from()
                : span.from() < oldEnd ? newEnd : span.from() + newEnd - oldEnd;
            int to = span.to() < start ? span.to() : span.to() < oldEnd ? start : span.to() + newEnd - oldEnd;

            add(out, span.withRange(from, to));
        }

        return out.isEmpty() ? EMPTY : new TextSpans(List.copyOf(out));
    }

    @Override
    public boolean equals(Object object)
    {
        return object instanceof TextSpans other && this.toData().equals(other.toData());
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(this.spans.size());
    }
}
