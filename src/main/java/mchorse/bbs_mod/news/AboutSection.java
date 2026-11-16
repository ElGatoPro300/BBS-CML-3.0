package mchorse.bbs_mod.news;

import java.util.List;

/** Grouped About section with an accent color and ordered banner entries. */
public record AboutSection(String id, String title, int color, List<AboutEntry> entries)
{
    public AboutSection
    {
        id = id == null ? "" : id.trim();
        title = title == null ? "" : title.trim();
        entries = entries == null ? List.of() : List.copyOf(entries);
    }
}
