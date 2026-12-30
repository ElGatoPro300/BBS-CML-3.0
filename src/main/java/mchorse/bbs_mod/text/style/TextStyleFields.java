package mchorse.bbs_mod.text.style;

import mchorse.bbs_mod.utils.colors.Color;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The properties a text can have. Their IDs are in the files and are the names of their tracks. */
public final class TextStyleFields
{
    public static final String TYPOGRAPHY = "typography";

    public static final String FILL = "fill";
    public static final String STROKE = "stroke";
    public static final String SHADOW = "shadow";
    public static final String BACKGROUND = "background";
    public static final String MOTION = "motion";
    public static final String KARAOKE_GROUP = "karaoke";

    private static final int BLACK = 0xFF000000;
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

    public static final TextStyleField<Integer> GRADIENT = add(TextStyleField.option("fill_gradient", FILL, "none", "linear", "radial"));
    public static final TextStyleField<Color> GRADIENT_COLOR = add(TextStyleField.color("fill_gradient_color", FILL, 0xFFFFFFFF));
    public static final TextStyleField<Float> GRADIENT_ANGLE = add(TextStyleField.number("fill_gradient_angle", FILL, 90F, -360F, 360F));

    /** From the letters outwards. */
    public static final List<Stroke> STROKES = List.of(stroke(1, BLACK), stroke(2, 0xFFFFFFFF), stroke(3, BLACK));
    /** From the front to the back. */
    public static final List<Shadow> SHADOWS = List.of(shadow(1), shadow(2));

    public static final TextStyleField<Float> BOX_RADIUS = add(TextStyleField.number("box_radius", BACKGROUND, 0F, 0F, 100F));
    public static final TextStyleField<Boolean> BOX_LINES = add(TextStyleField.flag("box_lines", BACKGROUND));

    private static final String[] EFFECTS = {"none", "appear", "fade", "rise", "drop", "zoom", "spin"};

    public static final TextStyleField<Integer> IN = add(TextStyleField.option("motion_in", MOTION, EFFECTS));
    public static final TextStyleField<Integer> OUT = add(TextStyleField.option("motion_out", MOTION, EFFECTS));
    public static final TextStyleField<Integer> MOTION_UNIT = add(TextStyleField.option("motion_unit", MOTION, "letter", "word", "line"));
    public static final TextStyleField<Float> MOTION_OVERLAP = add(TextStyleField.number("motion_overlap", MOTION, 0.5F, 0F, 1F));
    public static final TextStyleField<Integer> MOTION_EASE = add(TextStyleField.option("motion_ease", MOTION, "smooth", "linear", "overshoot", "bounce"));
    public static final TextStyleField<Integer> KARAOKE = add(TextStyleField.option("karaoke", KARAOKE_GROUP, "none", "letters", "words", "word"));
    public static final TextStyleField<Color> KARAOKE_COLOR = add(TextStyleField.color("karaoke_color", KARAOKE_GROUP, 0xFFFFCC00));
    public static final TextStyleField<Float> KARAOKE_SIZE = add(TextStyleField.number("karaoke_size", KARAOKE_GROUP, 1F, 0.1F, 5F));

    /* A subtitle knows when it starts and ends. In ticks */
    public static final TextStyleField<Float> IN_TIME = TextStyleField.number("motion_in_time", MOTION, 20F, 0F, 1200F);
    public static final TextStyleField<Float> OUT_TIME = TextStyleField.number("motion_out_time", MOTION, 20F, 0F, 1200F);
    public static final TextStyleField<Boolean> KARAOKE_MANUAL = TextStyleField.flag("karaoke_manual", KARAOKE_GROUP);

    /* A label does not: its keyframes say it */
    public static final TextStyleField<Float> IN_PROGRESS = TextStyleField.number("motion_in_progress", MOTION, 1F, 0F, 1F);
    public static final TextStyleField<Float> OUT_PROGRESS = TextStyleField.number("motion_out_progress", MOTION, 0F, 0F, 1F);
    public static final TextStyleField<Float> KARAOKE_PROGRESS = TextStyleField.number("karaoke_progress", KARAOKE_GROUP, 0F, 0F, 1F);

    /** Whether the first stroke of a label is made as the others, and not of copies of the text as it always was. */
    public static final TextStyleField<Boolean> STROKE_ROUND = TextStyleField.flag("stroke_round", STROKE);

    /* What a subtitle has always had as its own properties */
    public static final TextStyleField<Float> SIZE = TextStyleField.number("font_size", TYPOGRAPHY, 1F, 0.1F, 50F);
    public static final TextStyleField<Float> LEADING = TextStyleField.number("font_leading", TYPOGRAPHY, 12F, 1F, 200F);

    /* What only some letters of a text have */
    public static final TextStyleField<Color> LETTER_COLOR = TextStyleField.color("letter_color", FILL, 0xFFFFFFFF);
    public static final TextStyleField<Float> LETTER_SIZE = TextStyleField.number("letter_size", TYPOGRAPHY, 1F, 0.1F, 20F);

    /** What can be given to some letters of a text. */
    public static final List<TextStyleField<?>> LETTER = List.of(LETTER_COLOR, LETTER_SIZE, BOLD, ITALIC, UNDERLINE, STRIKETHROUGH, TRACKING, CASE, SCRIPT, BASELINE);
    public static final List<TextStyleField<?>> SUBTITLE = with(SHARED, IN_TIME, OUT_TIME, KARAOKE_MANUAL, KARAOKE_PROGRESS);
    public static final List<TextStyleField<?>> LABEL = label();

    /* What both kinds of text have as their own properties, for the saved styles */
    public static final TextStyleField<Color> TEXT_COLOR = TextStyleField.color("text_color", FILL, 0xFFFFFFFF);
    public static final TextStyleField<Color> BOX_COLOR = TextStyleField.color("box_color", BACKGROUND, 0);
    public static final TextStyleField<Float> BOX_PADDING = TextStyleField.number("box_padding", BACKGROUND, 3F, -100F, 100F);

    /** What a saved style has. The size is not there: that of a subtitle and that of a label are not alike. */
    public static final List<TextStyleField<?>> SAVED = saved();

    private static <T> TextStyleField<T> add(TextStyleField<T> field)
    {
        SHARED.add(field);

        return field;
    }

    private static Stroke stroke(int i, int color)
    {
        String id = "stroke" + i + "_";

        return new Stroke(add(TextStyleField.number(id + "width", STROKE, 0F, 0F, 16F)), add(TextStyleField.color(id + "color", STROKE, color)));
    }

    private static Shadow shadow(int i)
    {
        String id = "drop" + i + "_";

        return new Shadow(
            add(TextStyleField.color(id + "color", SHADOW, 0)),
            add(TextStyleField.number(id + "x", SHADOW, 1F, -100F, 100F)),
            add(TextStyleField.number(id + "y", SHADOW, 1F, -100F, 100F)),
            add(TextStyleField.number(id + "blur", SHADOW, 0F, 0F, 32F)),
            add(TextStyleField.number(id + "spread", SHADOW, 0F, 0F, 16F))
        );
    }

    private static List<TextStyleField<?>> with(List<TextStyleField<?>> fields, TextStyleField<?>... more)
    {
        List<TextStyleField<?>> out = new ArrayList<>(fields);

        out.addAll(List.of(more));

        return Collections.unmodifiableList(out);
    }

    private static List<TextStyleField<?>> label()
    {
        List<TextStyleField<?>> out = new ArrayList<>(List.of(SIZE, LEADING));

        out.addAll(SHARED);
        out.add(out.indexOf(STROKES.get(1).width()), STROKE_ROUND);
        out.addAll(List.of(IN_PROGRESS, OUT_PROGRESS, KARAOKE_PROGRESS));
        /* A label has always had these as its own properties */
        out.removeAll(List.of(STROKES.get(0).width(), STROKES.get(0).color(), SHADOWS.get(0).x(), SHADOWS.get(0).y(), SHADOWS.get(0).color()));

        return Collections.unmodifiableList(out);
    }

    private static List<TextStyleField<?>> saved()
    {
        List<TextStyleField<?>> out = new ArrayList<>(List.of(TEXT_COLOR, BOX_COLOR, BOX_PADDING, LEADING, STROKE_ROUND, IN_TIME, OUT_TIME));

        out.addAll(SHARED);

        return Collections.unmodifiableList(out);
    }

    /** Whether a property of the style of a subtitle has this ID. */
    public static boolean has(String id)
    {
        return SUBTITLE.stream().anyMatch((field) -> field.id.equals(id));
    }

    private TextStyleFields()
    {}

    public record Stroke(TextStyleField<Float> width, TextStyleField<Color> color)
    {}

    public record Shadow(TextStyleField<Color> color, TextStyleField<Float> x, TextStyleField<Float> y, TextStyleField<Float> blur, TextStyleField<Float> spread)
    {}
}
