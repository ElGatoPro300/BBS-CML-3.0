package mchorse.bbs_mod.modifiers.trail;

/** Gives the axis a Trail is spaced on; {@code null} means plain time. */
@FunctionalInterface
public interface TrailAxisProvider
{
    TrailAxis of(TrailModifier trail, boolean distance);

    /** @return how far the limbs of a Trail that measures them went, or {@code null} when it goes by the form ({@link TrailLimbTravel}) */
    default TrailAxis travel(TrailModifier trail)
    {
        return null;
    }
}
