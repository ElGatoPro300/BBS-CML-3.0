package mchorse.bbs_mod.forms.shape;

import java.util.Locale;

/**
 * Everything that tells one shape from another, one block big and around its middle. It goes in a text and back, which is the id of its model. Zero-UI.
 *
 * @param detail   sides around it
 * @param rings    sides the other way
 * @param inner    the hole of a ring, from 0 to the whole of it
 * @param closed   whether a cylinder or a cone has ends
 * @param smooth   whether the light goes around its sides, or each one is flat
 * @param inside   whether it is seen from inside
 * @param twoSided whether it is seen from both
 * @param mapped   whether each part takes its own piece of the picture
 * @param repeatX  times the picture is on it; under 0 it is mirrored
 * @param offsetX  in pictures
 * @param round    how far from the edge of a cube it starts to be rounded, in pixels
 * @param segments faces from each side of a rounded edge to its middle
 */
public record ShapeSpec(
    ShapeKind kind, int detail, int rings, float inner, boolean closed, boolean smooth, boolean inside, boolean twoSided, boolean mapped, float repeatX, float repeatY, float offsetX, float offsetY, float round, int segments
)
{
    public static final int MIN_DETAIL = 3;
    public static final int MAX_DETAIL = 128;
    public static final int MAX_SEGMENTS = 6;
    /** Half of the cube. */
    public static final float MAX_ROUND = 8F;

    private static final String PREFIX = "shape:";
    private static final int FIELDS = 15;
    /** How finely the picture and the hole are placed: what changes less is the same shape. */
    private static final float STEP = 10000F;

    public static boolean isShape(String id)
    {
        return id != null && id.startsWith(PREFIX);
    }

    /** @return the shape of an {@link #id()}, or {@code null} for a text that is not one */
    public static ShapeSpec parse(String id)
    {
        String[] fields = isShape(id) ? id.substring(PREFIX.length()).split("/") : new String[0];

        if (fields.length != FIELDS)
        {
            return null;
        }

        try
        {
            return new ShapeSpec(
                ShapeKind.fromId(fields[0]), Integer.parseInt(fields[1]), Integer.parseInt(fields[2]), Float.parseFloat(fields[3]),
                fields[4].equals("1"), fields[5].equals("1"), fields[6].equals("1"), fields[7].equals("1"), fields[8].equals("1"),
                Float.parseFloat(fields[9]), Float.parseFloat(fields[10]), Float.parseFloat(fields[11]), Float.parseFloat(fields[12]), Float.parseFloat(fields[13]), Integer.parseInt(fields[14])
            );
        }
        catch (NumberFormatException exception)
        {
            return null;
        }
    }

    private static int detail(int detail)
    {
        return Math.max(MIN_DETAIL, Math.min(MAX_DETAIL, detail));
    }

    private static float round(float value)
    {
        return Float.isFinite(value) ? Math.round(value * STEP) / STEP : 0F;
    }

    /** The picture goes on by itself, so whole pictures of offset are none. */
    private static float wrap(float offset)
    {
        return round(offset - (float) Math.floor(offset));
    }

    private static String flag(boolean flag)
    {
        return flag ? "1" : "0";
    }

    private static String number(float number)
    {
        /* The sum takes the sign away from a zero */
        return String.format(Locale.ROOT, "%.4f", number + 0F);
    }

    /** What a kind does not use is always the same, so that two shapes that look alike are one. */
    public ShapeSpec
    {
        detail = kind.round ? detail(detail) : 0;
        rings = kind.ringed ? detail(rings) : 0;
        inner = kind == ShapeKind.RING ? round(Math.max(0F, Math.min(1F, inner))) : 0F;
        closed = closed && kind.ended;
        smooth = smooth && kind.round;
        mapped = mapped && kind.isMappable();
        repeatX = mapped ? Math.copySign(1F, repeatX) : round(repeatX);
        repeatY = mapped ? Math.copySign(1F, repeatY) : round(repeatY);
        offsetX = mapped ? 0F : wrap(offsetX);
        offsetY = mapped ? 0F : wrap(offsetY);
        round = kind == ShapeKind.CUBE ? round(Math.max(0F, Math.min(MAX_ROUND, round))) : 0F;
        segments = round > 0F ? Math.max(1, Math.min(MAX_SEGMENTS, segments)) : 0;
    }

    /** @return the same with its edges rounded, if it is a cube */
    public ShapeSpec rounded(float round, int segments)
    {
        return new ShapeSpec(
            this.kind, this.detail, this.rings, this.inner, this.closed, this.smooth, this.inside, this.twoSided, this.mapped, this.repeatX, this.repeatY, this.offsetX, this.offsetY, round, segments
        );
    }

    public String id()
    {
        return PREFIX + String.join(
            "/", this.kind.id, String.valueOf(this.detail), String.valueOf(this.rings), number(this.inner), flag(this.closed), flag(this.smooth), flag(this.inside), flag(this.twoSided), flag(this.mapped),
            number(this.repeatX), number(this.repeatY), number(this.offsetX), number(this.offsetY),
            number(this.round), String.valueOf(this.segments)
        );
    }
}
