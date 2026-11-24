package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.utils.interps.IInterp;

/**
 * The fade by distance of a Trail copy that is left to be applied once the copy is composed with the other generators of the
 * stack: it needs to know how far they set the copy apart from the form (the offset of an Array), which no level knows alone.
 * Zero-UI.
 */
public record CopyFade(
    TrailThreshold threshold,
    TrailAxis path,
    double first,
    double tick,
    double time,
    double timeShift,
    IInterp entry,
    IInterp exit
)
{
    /** @param separation blocks the composed copy is set apart from the form by the offsets of the nesting */
    public double factor(double separation)
    {
        return this.threshold.factor(this.path, this.first, this.tick, this.time, this.timeShift, this.entry, this.exit, separation);
    }
}
