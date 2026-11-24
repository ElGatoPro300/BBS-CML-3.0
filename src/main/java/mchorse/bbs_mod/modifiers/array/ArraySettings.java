package mchorse.bbs_mod.modifiers.array;

import mchorse.bbs_mod.utils.interps.IInterp;

/**
 * The basic parameters of an Array resolved for one tick (keys and rules already applied). Immutable.
 *
 * @param fitType        how the number of copies is decided
 * @param count          copies of a fixed count, the original included
 * @param length         length in blocks of a fit to length
 * @param relativeX      factor on the size of the form along X (likewise Y and Z)
 * @param constantX      distance in blocks along X (likewise Y and Z)
 * @param space          the space the translation of the step is measured in
 * @param delay          ticks each copy lags behind the previous one
 * @param delayPosition  the delay also moves the place of the copy, not only its pose
 * @param minOpacity     opacity of the last copy (0..1)
 * @param interpolation  key of {@code Interpolations.MAP} shaping the fade of the opacity
 * @param opacityCurve   curve of the opacity along the copies, or {@code null} to use {@code interpolation}
 * @param reverseOpacity the last copies are the most opaque
 * @param shadows        whether copies cast shadows (the base form always does)
 * @param fadeIn         ticks a copy takes to reach full opacity once it has a past
 * @param master         factor on the opacity of every copy (1 = steady)
 * @param maxCopies      the most copies, the original included, any fit may produce
 */
public record ArraySettings(
    ArrayFitType fitType,
    int count,
    double length,
    double relativeX,
    double relativeY,
    double relativeZ,
    double constantX,
    double constantY,
    double constantZ,
    ArraySpace space,
    double delay,
    boolean delayPosition,
    double minOpacity,
    String interpolation,
    IInterp opacityCurve,
    boolean reverseOpacity,
    boolean shadows,
    double fadeIn,
    double master,
    int maxCopies
)
{
    public static final int DEFAULT_MAX_COPIES = 1000;
}
