package mchorse.bbs_mod.forms.forms.particlegroup;

/**
 * Whether two emitters are of the same kind: the particle and its arguments, and how it is given off (once or every few ticks, how many,
 * from what shape). Two emitters of one kind can be the two halves of a trail that was cut (EM1); the places, the speed and the other
 * values are not part of the kind, since they are what the keys animate. The values compared are the ones the emitter holds, not its keys.
 */
public final class ParticleEmitterKind
{
    private ParticleEmitterKind()
    {}

    public static boolean same(ParticleEmitterEntry a, ParticleEmitterEntry b)
    {
        return a.particle.get().equals(b.particle.get())
            && a.arguments.get().equals(b.arguments.get())
            && a.burst.get().equals(b.burst.get())
            && a.count.get().equals(b.count.get())
            && a.frequency.get().equals(b.frequency.get())
            && a.shape.get().equals(b.shape.get());
    }
}
