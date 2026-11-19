package mchorse.bbs_mod.film.replays.pov.actions;

import java.util.List;

/** Detached command assistance, sampled from the source screen or authored as a step keyframe. */
public record PovChatSuggestions(List<Entry> entries, int start, int selected, int offset, int hovered,
    String suffix, List<PovText> messages)
{
    public record Entry(String text, PovText tooltip)
    {}

    public static PovChatSuggestions empty()
    {
        return new PovChatSuggestions(List.of(), 0, 0, 0, -1, "", List.of());
    }

    public PovChatSuggestions
    {
        entries = List.copyOf(entries);
        messages = List.copyOf(messages);
    }
}
