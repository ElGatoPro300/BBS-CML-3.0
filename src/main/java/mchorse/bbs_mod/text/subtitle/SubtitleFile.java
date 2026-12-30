package mchorse.bbs_mod.text.subtitle;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads and writes the SRT and WebVTT formats. */
public final class SubtitleFile
{
    private static final String TIME = "(?:(\\d+):)?(\\d{1,2}):(\\d{1,2})[,.](\\d{1,3})";
    private static final Pattern TIMES = Pattern.compile("^\\s*" + TIME + "\\s*-->\\s*" + TIME + ".*$");

    private SubtitleFile()
    {}

    /** SRT files say nothing about their encoding: the ones that are not UTF-8 are nearly always of Windows. */
    public static String decode(byte[] bytes)
    {
        if (bytes.length >= 2 && (bytes[0] == (byte) 0xFF && bytes[1] == (byte) 0xFE || bytes[0] == (byte) 0xFE && bytes[1] == (byte) 0xFF))
        {
            return new String(bytes, StandardCharsets.UTF_16);
        }

        try
        {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();

            return text.startsWith("\uFEFF") ? text.substring(1) : text;
        }
        catch (CharacterCodingException exception)
        {
            return new String(bytes, Charset.forName("windows-1252"));
        }
    }

    /** Reads the subtitles of either format, in the order they appear. What is not one is left out. */
    public static List<SubtitleCue> read(String source)
    {
        String[] lines = source.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        List<SubtitleCue> out = new ArrayList<>();

        for (int i = 0; i < lines.length; i++)
        {
            Matcher times = TIMES.matcher(lines[i]);

            if (!times.matches())
            {
                continue;
            }

            StringBuilder text = new StringBuilder();

            while (i + 1 < lines.length && !lines[i + 1].isBlank() && !startsCue(lines, i + 1))
            {
                i += 1;
                text.append(text.isEmpty() ? "" : "\n").append(lines[i].strip());
            }

            SubtitleCue cue = SubtitleMarkup.read(time(times, 1), time(times, 5), text.toString());

            if (cue.end() > cue.start() && !cue.text().isBlank())
            {
                out.add(cue);
            }
        }

        out.sort(Comparator.comparingLong(SubtitleCue::start));

        return out;
    }

    /** Some files have no empty line between the subtitles. */
    private static boolean startsCue(String[] lines, int i)
    {
        return TIMES.matcher(lines[i]).matches() || lines[i].strip().matches("\\d+") && i + 1 < lines.length && TIMES.matcher(lines[i + 1]).matches();
    }

    private static long time(Matcher matcher, int group)
    {
        long hours = matcher.group(group) == null ? 0L : Long.parseLong(matcher.group(group));
        String fraction = (matcher.group(group + 3) + "00").substring(0, 3);

        return ((hours * 60L + Long.parseLong(matcher.group(group + 1))) * 60L + Long.parseLong(matcher.group(group + 2))) * 1000L + Long.parseLong(fraction);
    }

    public static String write(List<SubtitleCue> cues, boolean vtt)
    {
        StringBuilder out = new StringBuilder(vtt ? "WEBVTT\n\n" : "");
        int index = 1;

        for (SubtitleCue cue : cues)
        {
            String text = SubtitleMarkup.write(cue.text(), cue.spans(), vtt);

            if (!text.isEmpty())
            {
                out.append(index++).append('\n').append(format(cue.start(), vtt)).append(" --> ").append(format(cue.end(), vtt)).append('\n').append(text).append("\n\n");
            }
        }

        return out.toString();
    }

    private static String format(long time, boolean vtt)
    {
        return String.format(Locale.ROOT, "%02d:%02d:%02d%c%03d", time / 3600000L, time / 60000L % 60L, time / 1000L % 60L, vtt ? '.' : ',', time % 1000L);
    }
}
