package mchorse.bbs_mod.modifiers.motionlines;

import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.motion.MotionPace;
import mchorse.bbs_mod.modifiers.motion.MotionPath;
import mchorse.bbs_mod.modifiers.motion.MotionTolerance;

import java.util.List;
import java.util.Map;

/**
 * How much the motion of each bone of a piece counts, by the tolerance. As in a Smear, a limb counts for what it does by itself next to the piece, and for what the
 * piece does as a whole: an arm that swings leaves the body without lines, and a body that dashes gives them to the arm too. Zero-UI.
 */
final class MotionLineSpeed
{
    private final GeometryPiece piece;
    private final String top;
    private final Map<String, List<GeometryPiece.Part>> hanging;
    /** Everything as if it only went along with the top. */
    private final List<GeometryPiece.Part> whole;
    private final MotionPace seen;
    private final MotionPace own;
    private final int end;

    MotionLineSpeed(GeometryPiece piece, MotionPath path, MotionTolerance tolerance)
    {
        this.piece = piece;
        this.top = piece.top();
        this.hanging = piece.hanging(this.top);
        this.whole = piece.limb(this.top, piece.parts()).parts();
        this.seen = new MotionPace(path, tolerance);
        this.own = new MotionPace(path.within(this.top), tolerance);
        this.end = path.end();
    }

    boolean isAny()
    {
        return this.seen.factor(this.whole, 0, this.end) > 0F || this.own.factor(this.piece.parts(), 0, this.end) > 0F;
    }

    /** @return how much the motion of a bone counts between two steps of the way, 0 to 1 */
    float factor(String bone, int from, int to)
    {
        float most = this.seen.factor(this.whole, from, to);

        for (String limb : this.piece.upFrom(bone, this.top))
        {
            if (!limb.equals(this.top))
            {
                most = Math.max(most, this.own.factor(this.hanging.getOrDefault(limb, List.of()), from, to));
            }
        }

        return most;
    }
}
