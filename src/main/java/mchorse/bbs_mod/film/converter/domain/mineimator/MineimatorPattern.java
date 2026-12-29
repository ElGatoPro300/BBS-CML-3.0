package mchorse.bbs_mod.film.converter.domain.mineimator;

/**
 * How a spotlight places its picture. A light here only has a size for it, so the rest goes into
 * the picture itself, which can only be for the whole film.
 *
 * @param size how big the picture is, 1 when it fills the cone
 * @param baked what goes into the picture, or {@code null}
 * @param exact whether that is all there is
 */
public record MineimatorPattern(double size, Baked baked, boolean exact)
{
    public static final MineimatorPattern PLAIN = new MineimatorPattern(1D, null, true);

    /** The sizes of the light, in the ones of the program: there a bigger one makes the picture smaller. */
    private static final double SMALLEST = 0.25D;
    private static final double BIGGEST = 10D;

    /** Where each point of the cone takes its color from. From 0 to 1, down and to the right. */
    public record Baked(double scaleX, double scaleY, double offsetX, double offsetY, double repeatX, double repeatY)
    {
        /** From 0 to 1, or -1 when the picture does not get there. */
        public double getX(double x)
        {
            return get(x, this.scaleX, this.offsetX, this.repeatX);
        }

        public double getY(double y)
        {
            return get(y, this.scaleY, this.offsetY, this.repeatY);
        }

        private static double get(double point, double scale, double offset, double repeat)
        {
            double place = (point + offset / 2D - 0.5D) * scale + 0.5D;

            if (place < 0D || place > 1D)
            {
                return -1D;
            }

            double part = place * repeat;

            return part - Math.floor(part);
        }
    }

    /** The one of a spotlight at the frame the project is at. */
    public static MineimatorPattern of(MineimatorNode light)
    {
        double scaleX = light.get(MineimatorValue.LIGHT_GOBO_SCALE_X);
        double scaleY = light.get(MineimatorValue.LIGHT_GOBO_SCALE_Y);
        double offsetX = light.get(MineimatorValue.LIGHT_SPOT_GOBO_H_OFFSET);
        double offsetY = light.get(MineimatorValue.LIGHT_SPOT_GOBO_V_OFFSET);
        double repeatX = light.get(MineimatorValue.LIGHT_SPOT_GOBO_H_REPEAT);
        double repeatY = light.get(MineimatorValue.LIGHT_SPOT_GOBO_V_REPEAT);
        boolean fixedScale = light.isFixed(MineimatorValue.LIGHT_GOBO_SCALE_X) && light.isFixed(MineimatorValue.LIGHT_GOBO_SCALE_Y);
        boolean fixedOffset = light.isFixed(MineimatorValue.LIGHT_SPOT_GOBO_H_OFFSET) && light.isFixed(MineimatorValue.LIGHT_SPOT_GOBO_V_OFFSET);
        boolean fixedRepeat = light.isFixed(MineimatorValue.LIGHT_SPOT_GOBO_H_REPEAT) && light.isFixed(MineimatorValue.LIGHT_SPOT_GOBO_V_REPEAT);
        boolean centered = fixedOffset && offsetX == 0D && offsetY == 0D;
        boolean even = scaleX == scaleY && scaleX >= SMALLEST && scaleX <= BIGGEST;
        /* The offset is in the cone and not in the picture, so it can only be in it with a size that does not change */
        boolean whole = fixedScale && fixedOffset && !(centered && even);
        double bakedRepeatX = fixedRepeat ? repeatX : 1D;
        double bakedRepeatY = fixedRepeat ? repeatY : 1D;
        Baked baked = whole
            ? new Baked(scaleX, scaleY, offsetX, offsetY, bakedRepeatX, bakedRepeatY)
            : new Baked(1D, 1D, 0D, 0D, bakedRepeatX, bakedRepeatY);
        double scale = (Math.abs(scaleX) + Math.abs(scaleY)) / 2D;

        return new MineimatorPattern(
            whole ? 1D : 1D / Math.max(SMALLEST, Math.min(BIGGEST, scale)),
            whole || bakedRepeatX != 1D || bakedRepeatY != 1D ? baked : null,
            fixedRepeat && (whole || centered && even)
        );
    }
}
