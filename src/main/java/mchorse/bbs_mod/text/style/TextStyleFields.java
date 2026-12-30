package mchorse.bbs_mod.text.style;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The properties a text can have. Their IDs are in the files and are the names of their tracks. */
public final class TextStyleFields
{
    public static final String TYPOGRAPHY = "typography";

    private static final List<TextStyleField<?>> SHARED = new ArrayList<>();

    public static final TextStyleField<Boolean> BOLD = add(TextStyleField.flag("font_bold", TYPOGRAPHY));
    public static final TextStyleField<Boolean> ITALIC = add(TextStyleField.flag("font_italic", TYPOGRAPHY));
    public static final TextStyleField<Boolean> UNDERLINE = add(TextStyleField.flag("font_underline", TYPOGRAPHY));
    public static final TextStyleField<Boolean> STRIKETHROUGH = add(TextStyleField.flag("font_strikethrough", TYPOGRAPHY));
    public static final TextStyleField<Float> TRACKING = add(TextStyleField.number("font_tracking", TYPOGRAPHY, 0F, -20F, 100F));
    public static final TextStyleField<Boolean> KERNING = add(TextStyleField.flag("font_kerning", TYPOGRAPHY));
    public static final TextStyleField<Integer> CASE = add(TextStyleField.option("font_case", TYPOGRAPHY, "normal", "upper", "lower", "small_caps"));
    public static final TextStyleField<Integer> SCRIPT = add(TextStyleField.option("font_script", TYPOGRAPHY, "normal", "super", "sub"));
    public static final TextStyleField<Float> BASELINE = add(TextStyleField.number("font_baseline", TYPOGRAPHY, 0F, -100F, 100F));
    public static final TextStyleField<Boolean> JUSTIFY = add(TextStyleField.flag("font_justify", TYPOGRAPHY));

    /* What a subtitle has always had as its own properties */
    public static final TextStyleField<Float> SIZE = TextStyleField.number("font_size", TYPOGRAPHY, 1F, 0.1F, 50F);
    public static final TextStyleField<Float> LEADING = TextStyleField.number("font_leading", TYPOGRAPHY, 12F, 1F, 200F);

    public static final List<TextStyleField<?>> SUBTITLE = Collections.unmodifiableList(SHARED);
    public static final List<TextStyleField<?>> LABEL = label();

    private static <T> TextStyleField<T> add(TextStyleField<T> field)
    {
        SHARED.add(field);

        return field;
    }

    private static List<TextStyleField<?>> label()
    {
        List<TextStyleField<?>> out = new ArrayList<>(List.of(SIZE, LEADING));

        out.addAll(SHARED);

        return Collections.unmodifiableList(out);
    }

    /** Whether a property of the style of a subtitle has this ID. */
    public static boolean has(String id)
    {
        return SHARED.stream().anyMatch((field) -> field.id.equals(id));
    }

    private TextStyleFields()
    {}
}
