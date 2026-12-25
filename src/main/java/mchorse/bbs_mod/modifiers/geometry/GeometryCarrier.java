package mchorse.bbs_mod.modifiers.geometry;

import mchorse.bbs_mod.modifiers.motion.MotionFrame;
import mchorse.bbs_mod.modifiers.motion.MotionPaths;
import mchorse.bbs_mod.modifiers.motion.MotionSettings;
import mchorse.bbs_mod.modifiers.motion.PieceMotion;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The form a body part hangs from, as something that takes it along. In a turn, what is held far from the middle goes much further than who holds it, in the same time and by the same angle. Zero-UI.
 *
 * @param motion  where that form comes from
 * @param parts   everything it is drawn with; there is at least one
 * @param carrier the one it hangs from itself, or {@code null}
 * @param shaping the modifiers that change its shape in this draw
 */
public record GeometryCarrier(MotionPaths motion, List<GeometryPiece.Part> parts, GeometryCarrier carrier, Set<String> shaping)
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

        return times(settings, carrier.motion, carrier.parts, carrier.carrier) * ratio(settings, motion, parts, carrier);
    }

    /** How many times further than what it hangs from directly something goes, besides what it does by itself; 1 for as far or less. */
    private static float ratio(MotionSettings settings, MotionPaths motion, List<GeometryPiece.Part> parts, GeometryCarrier carrier)
    {
        MotionSettings own = new MotionSettings(settings.window(), MotionFrame.OWN, settings.cutDistance(), settings.tolerance(), settings.manual(), settings.manualWorld());
        float all = PieceMotion.longest(parts, motion.get(settings));
        float expected = PieceMotion.longest(carrier.parts, carrier.motion.get(settings)) + PieceMotion.longest(parts, motion.get(own));

        return Math.max(1F, all / Math.max(STILL, expected));
    }

    /**
     * How many times further something goes than each of the ones that carry it and are changed by the same modifier, from the one it hangs from up. What is changed next to them has to go on from
     * what is done to them.
     *
     * @param modifier the one that asks
     * @return an empty list when what it hangs from is left as it is
     */
    public static List<Float> held(MotionSettings settings, MotionPaths motion, List<GeometryPiece.Part> parts, GeometryCarrier carrier, String modifier)
    {
        List<Float> held = new ArrayList<>();
        float times = 1F;

        while (carrier != null && carrier.shaping.contains(modifier))
        {
            times *= ratio(settings, motion, parts, carrier);
            held.add(times);
            motion = carrier.motion;
            parts = carrier.parts;
            carrier = carrier.carrier;
        }

        return held;
    }

    public GeometryCarrier
    {
        parts = List.copyOf(parts);
        shaping = Set.copyOf(shaping);
    }
}
