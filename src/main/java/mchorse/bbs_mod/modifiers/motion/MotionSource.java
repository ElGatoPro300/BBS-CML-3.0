package mchorse.bbs_mod.modifiers.motion;

import java.util.List;

/**
 * Where a form comes from, given by whoever draws it: what was recorded, or an evaluation of the past. Zero-UI.
 *
 * <p>It answers with the motion <em>that is drawn</em>. Under a Step Interpolation the start of the window is the hold before the one that is shown,
 * however short the window is, and the age of that sample is the ticks between the two.</p>
 */
@FunctionalInterface
public interface MotionSource
{
    /** A form nothing is known of but that it is there. */
    MotionSource STILL = (window) -> List.of(MotionSample.REST);

    /**
     * @param window how far back, in ticks; 0 asks only for the present
     * @return the samples from the present (age 0, always there) back to the start of the window, or to where the past ends
     */
    List<MotionSample> samples(float window);
}
