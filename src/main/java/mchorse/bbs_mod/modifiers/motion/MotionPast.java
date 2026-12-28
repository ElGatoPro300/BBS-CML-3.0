package mchorse.bbs_mod.modifiers.motion;

/** What was drawn at a moment of the past. Zero-UI. */
@FunctionalInterface
public interface MotionPast<S>
{
    /**
     * @param held whether it stood still around that moment: it is then the one of the nearest frame, as a blend of two could take in the hold before or
     *             after. If not, it is what was between the two frames
     * @return {@code null} when it is not known
     */
    S at(double time, boolean held);
}
