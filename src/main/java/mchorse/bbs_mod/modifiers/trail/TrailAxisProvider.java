package mchorse.bbs_mod.modifiers.trail;

/** Gives the axis a Trail is spaced on; {@code null} means plain time. */
@FunctionalInterface
public interface TrailAxisProvider
{
    TrailAxis of(TrailModifier trail, boolean distance);
}
