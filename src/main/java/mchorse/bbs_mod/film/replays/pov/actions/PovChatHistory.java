package mchorse.bbs_mod.film.replays.pov.actions;

import java.util.List;

/** Rich text is opaque imported data; only client adapters parse Minecraft text components. */
public record PovChatHistory(List<Line> lines)
{
    public record Line(String richText, String text, float created, int indicatorColor)
    {
        public Line(String richText, String text, float created)
        {
            this(richText, text, created, -1);
        }
    }

    public PovChatHistory
    {
        lines = List.copyOf(lines);
    }
}
