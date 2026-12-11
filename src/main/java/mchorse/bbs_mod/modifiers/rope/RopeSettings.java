package mchorse.bbs_mod.modifiers.rope;

/**
 * One rope modifier as it is at a tick, with every keyed parameter resolved. The renderer reads
 * only this: it never reads the modifier.
 *
 * @param castRod      whether the rod the rope comes out of is drawn with its line out
 * @param bobbers      {@code null} for the ropes that have none
 * @param particles    {@code null} for the ropes that have none
 * @param color        packed ARGB of the rope, its first alternating color for a ribbon
 * @param color2       the second alternating color of a ribbon
 * @param opacity      the envelope of the modifier
 * @param replay       the uid of the destination replay ({@code ""} when none)
 * @param nextReplay   the one of the next key, {@code replay} itself when the destination is not on its way to another
 * @param replayMix    how far the way from {@code replay} to {@code nextReplay} has gone, 0 to 1
 * @param member       the bone of the destination ({@code ""} for the replay itself)
 * @param blend        how far the change to the destination mode of now has gone: below 1 the end is on its way from the
 *                     other mode
 */
public record RopeSettings(
    RopeGrip grip,
    boolean castRod,
    BobberSettings bobbers,
    FishingParticles particles,
    RopeCurve curve,
    RopeStyle style,
    int segments,
    float thickness,
    float extraSag,
    int color,
    int color2,
    float opacity,
    RopeHand hand,
    RopeAnchor originAnchor,
    float originX,
    float originY,
    float originZ,
    RopeDestination destination,
    RopeAnchor destinationAnchor,
    RopeHand destinationHand,
    String replay,
    String nextReplay,
    float replayMix,
    String member,
    float offsetX,
    float offsetY,
    float offsetZ,
    double pointX,
    double pointY,
    double pointZ,
    boolean relative,
    float blend
)
{}
