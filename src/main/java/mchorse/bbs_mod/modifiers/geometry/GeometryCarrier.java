package mchorse.bbs_mod.modifiers.geometry;

import mchorse.bbs_mod.modifiers.motion.MotionFrame;
import mchorse.bbs_mod.modifiers.motion.MotionPaths;
import mchorse.bbs_mod.modifiers.motion.MotionSettings;
import mchorse.bbs_mod.modifiers.motion.PieceMotion;

import java.util.List;

/**
 * The form a body part hangs from, as something that takes it along. In a turn, what is held far from the middle goes much further than who holds it, in the same time and by the same angle. Zero-UI.
 *
 * @param motion  where that form comes from
 * @param parts   everything it is drawn with; there is at least one
 * @param carrier the one it hangs from itself, or {@code null}
 */
public record GeometryCarrier(MotionPaths motion, List<GeometryPiece.Part> parts, GeometryCarrier carrier)
{
    /** A way shorter than this (blocks) is none. */
    private static final float STILL = 1.0E-3F;

    /**
     * How many times further than what carries it something goes, besides what it does by itself. What is measured in blocks on the one that carries it is that much longer here, for both to be the
     * same part of the turn.
     *
     * @param parts   everything it is drawn with
     * @param carrier what it hangs from, or {@code null} for nothing
     * @return 1 for what goes as far or less
     */
    public static float times(MotionSettings settings, MotionPaths motion, List<GeometryPiece.Part> parts, GeometryCarrier carrier)
    {
        if (carrier == null)
        {
            return 1F;
        }

        MotionSettings own = new MotionSettings(settings.window(), MotionFrame.OWN, settings.cutDistance(), settings.tolerance(), settings.manual(), settings.manualWorld());
        float all = PieceMotion.longest(parts, motion.get(settings));
        float expected = PieceMotion.longest(carrier.parts, carrier.motion.get(settings)) + PieceMotion.longest(parts, motion.get(own));

        return times(settings, carrier.motion, carrier.parts, carrier.carrier) * Math.max(1F, all / Math.max(STILL, expected));
    }

    public GeometryCarrier
    {
        parts = List.copyOf(parts);
    }
}
