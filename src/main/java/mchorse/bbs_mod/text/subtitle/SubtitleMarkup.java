package mchorse.bbs_mod.text.subtitle;

import mchorse.bbs_mod.text.style.StyledText;
import mchorse.bbs_mod.text.style.TextChar;
import mchorse.bbs_mod.text.style.TextCharStyle;
import mchorse.bbs_mod.text.style.TextSpans;
import mchorse.bbs_mod.text.style.TextStyle;
import mchorse.bbs_mod.text.style.TextStyleField;
import mchorse.bbs_mod.text.style.TextStyleFields;
import mchorse.bbs_mod.utils.colors.Color;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns the tags of the text of a subtitle file into looks of its letters, and back. */
final class SubtitleMarkup
{
    /** A tag, or a command of the ASS format that some SRT files have. */
    private static final Pattern TAG = Pattern.compile("<(/?)([a-zA-Z]*)([^>\\n]*)>|\\{\\\\[^}\\n]*}");
    private static final Pattern COLOR = Pattern.compile("color\\s*=\\s*[\"']?#?([0-9a-fA-F]{6})\\b");
    private static final Map<String, TextStyleField<Boolean>> FLAGS = Map.of(
        "b", TextStyleFields.BOLD, "i", TextStyleFields.ITALIC, "u", TextStyleFields.UNDERLINE, "s", TextStyleFields.STRIKETHROUGH
    );
    private static final Map<String, String> ENTITIES = Map.of("&lt;", "<", "&gt;", ">", "&nbsp;", "\u00A0", "&lrm;", "\u200E", "&rlm;", "\u200F");

    private SubtitleMarkup()
    {}

    /** @param color RGB, or a negative number for none */
    private record Open(String name, int color)
    {}

    static SubtitleCue read(long start, long end, String source)
    {
        StringBuilder text = new StringBuilder();
        List<Open> open = new ArrayList<>();
        TextSpans spans = TextSpans.EMPTY;
        Matcher matcher = TAG.matcher(source);
        int last = 0;

        while (matcher.find())
        {
            String name = matcher.group(2) == null ? "" : matcher.group(2).toLowerCase(Locale.ROOT);
            boolean timestamp = name.isEmpty() && matcher.group(3) != null && matcher.group(3).matches("[\\d:.]+");

            if (matcher.group(2) != null && !timestamp && !isTag(name))
            {
                continue;
            }

            spans = append(text, source.substring(last, matcher.start()), open, spans);
            last = matcher.end();

            if (matcher.group(2) == null || timestamp)
            {
                continue;
            }

            if (matcher.group(1).isEmpty())
            {
                Matcher color = COLOR.matcher(matcher.group(3));

                open.add(new Open(name, color.find() ? Integer.parseInt(color.group(1), 16) : -1));
            }
            else
            {
                close(open, name);
            }
        }

        spans = append(text, source.substring(last), open, spans);

        return new SubtitleCue(start, end, text.toString(), spans);
    }

    private static boolean isTag(String name)
    {
        return FLAGS.containsKey(name) || name.equals("font") || name.equals("c") || name.equals("v") || name.equals("lang") || name.equals("ruby") || name.equals("rt");
    }

    private static void close(List<Open> open, String name)
    {
        for (int i = open.size() - 1; i >= 0; i--)
        {
            if (open.get(i).name().equals(name))
            {
                open.remove(i);

                return;
            }
        }
    }

    private static TextSpans append(StringBuilder text, String part, List<Open> open, TextSpans spans)
    {
        int from = text.length();

        for (Map.Entry<String, String> entity : ENTITIES.entrySet())
        {
            part = part.replace(entity.getKey(), entity.getValue());
        }

        /* A bracket and a section sign start a formatting code */
        text.append(part.replace("&amp;", "&").replace("\u00A7", "").replace("[", "\\["));

        if (text.length() == from)
        {
            return spans;
        }

        for (Open tag : open)
        {
            if (FLAGS.containsKey(tag.name()))
            {
                spans = spans.with(from, text.length(), FLAGS.get(tag.name()), true);
            }

            if (tag.color() >= 0)
            {
                spans = spans.with(from, text.length(), TextStyleFields.LETTER_COLOR, Color.rgba(0xFF000000 | tag.color()));
            }
        }

        return spans;
    }

    static String write(String text, TextSpans spans, boolean vtt)
    {
        TextStyle style = new TextStyle();
        StringBuilder out = new StringBuilder();
        List<String> open = List.of();

        style.setSpans(spans);

        for (TextChar letter : StyledText.letters(text, "", style))
        {
            List<String> tags = letter.codePoint() == '\n' ? open : tagsOf(letter.style(), vtt);

            if (!tags.equals(open))
            {
                change(out, open, tags);
                open = tags;
            }

            String character = Character.toString(letter.codePoint());

            out.append(!vtt ? character : character.equals("&") ? "&amp;" : character.equals("<") ? "&lt;" : character.equals(">") ? "&gt;" : character);
        }

        change(out, open, List.of());

        /* An empty line would end the subtitle */
        return out.toString().replaceAll("\n[ \t]*(?=\n)", "").strip();
    }

    private static void change(StringBuilder out, List<String> from, List<String> to)
    {
        int same = 0;

        while (same < from.size() && same < to.size() && from.get(same).equals(to.get(same)))
        {
            same += 1;
        }

        for (int i = from.size() - 1; i >= same; i--)
        {
            out.append("</").append(from.get(i).split(" ")[0]).append('>');
        }

        for (int i = same; i < to.size(); i++)
        {
            out.append('<').append(to.get(i)).append('>');
        }
    }

    private static List<String> tagsOf(TextCharStyle style, boolean vtt)
    {
        List<String> tags = new ArrayList<>();

        if (style.color() != TextCharStyle.NO_COLOR && !vtt)
        {
            tags.add(String.format(Locale.ROOT, "font color=\"#%06x\"", style.color() & 0xFFFFFF));
        }

        if (style.bold())
        {
            tags.add("b");
        }

        if (style.italic())
        {
            tags.add("i");
        }

        if (style.underline())
        {
            tags.add("u");
        }

        return tags;
    }
}
