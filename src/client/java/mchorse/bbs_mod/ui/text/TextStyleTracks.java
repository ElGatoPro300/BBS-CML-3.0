package mchorse.bbs_mod.ui.text;

import mchorse.bbs_mod.api.replays.TrackPresentation;
import mchorse.bbs_mod.api.replays.TrackPresentationRegistry;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.text.style.TextStyleField;
import mchorse.bbs_mod.text.style.TextStyleFields;
import mchorse.bbs_mod.ui.UIKeys;

import java.util.List;

/** The names, colors and groups of the tracks of the style of a text. */
public final class TextStyleTracks
{
    private static final String PREFIX = "bbs.ui.text_style.";

    private TextStyleTracks()
    {}

    public static IKey label(TextStyleField<?> field)
    {
        return UIKeys.TEXT_STYLE.get(field.id);
    }

    public static IKey group(String group)
    {
        return UIKeys.TEXT_STYLE.get("group." + group);
    }

    public static IKey option(TextStyleField<?> field, int option)
    {
        return UIKeys.TEXT_STYLE.get(field.id + "." + field.options.get(option));
    }

    /** The tracks of a label. */
    public static void register(TrackPresentationRegistry registry)
    {
        register(registry, TextStyleFields.LABEL, "", "text", 0);
    }

    /** @param path what is before the ID of the property in the ID of its track */
    public static void register(TrackPresentationRegistry registry, List<TextStyleField<?>> fields, String path, String family, int order)
    {
        for (TextStyleField<?> field : fields)
        {
            registry.register(new TrackPresentation(path + field.id, PREFIX + field.id, color(field), "bbs:" + family + "_" + field.group, PREFIX + "group." + field.group, "", order++));
        }
    }

    private static int color(TextStyleField<?> field)
    {
        return switch (field.kind)
        {
            case COLOR -> 0xFF88BB;
            case FLAG -> 0xFFCC55;
            case OPTION -> 0x88DD88;
            case NUMBER -> 0x88BBFF;
        };
    }
}
