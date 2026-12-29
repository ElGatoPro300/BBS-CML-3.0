package mchorse.bbs_mod.modifiers.trail;

/** Tells how fast what a generator copies went. Zero-UI. */
@FunctionalInterface
public interface CopyPace
{
    /**
     * @param from the time a copy shows, and to which one it is a copy of
     * @return how much the fastest moment of its fastest limb between them counts, by the tolerance of the generator, 0 to 1
     */
    float fastest(CopyGenerator generator, double from, double to);
}
