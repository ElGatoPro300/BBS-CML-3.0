package mchorse.bbs_mod.particles.preset;

import java.util.List;
import java.util.Map;

/**
 * A preset of particles, as one JSON file holds it: a way of giving particles off (the particle that the game makes at an event, a trail,
 * a cloud) as one or more emitters with the values of an emitter of a Particle group. It is applied to a modifier or to a group, and
 * written from them. The codecs that read and write it are in {@link ParticlePresetCodecs}. Pure Java.
 *
 * @param category    a word that groups presets in the menu (for example {@code animals}); empty for none
 * @param name        the name the author gave it; the file name stands in when it is empty
 * @param translation the key of the name in the language files, for the presets that ship with the mod; empty for none
 * @param emitters    the emitters, at least one; the first is the one whose particle shows as the picture of the preset
 */
public record ParticlePreset(String category, String name, String translation, List<Emitter> emitters)
{
    /** The version of the format; a file of a later one is not read. */
    public static final int FORMAT = 1;
    /** The most emitters one preset holds. */
    public static final int MAX_EMITTERS = 64;

    /** How the particles of an emitter are spread, as the values of the shape of a Particle group. */
    public enum Shape
    {
        POINT("point"), BOX("box"), SPHERE("sphere"), RING("ring"), CONE("cone");

        public final String id;

        Shape(String id)
        {
            this.id = id;
        }

        /** @return the shape of a stored number, which is its place in this list */
        public static Shape of(int index)
        {
            Shape[] shapes = values();

            return shapes[Math.max(0, Math.min(index, shapes.length - 1))];
        }
    }

    /** Three numbers of an axis each. */
    public record Vec(float x, float y, float z)
    {
        public static final Vec ZERO = new Vec(0F, 0F, 0F);
    }

    /** A key of a track of an emitter: the tick is counted from the start of the preset. */
    public record Key(int tick, double value)
    {}

    /**
     * One emitter, with the values of an emitter of a Particle group.
     *
     * @param burst  one emission at {@code start}, and not one every {@code frequency} ticks from it
     * @param start  the tick it starts at, from the start of the preset
     * @param hitbox whether it gives particles off around the hitbox of what it is on, and not from an area of its own; only a modifier does
     *               (an emitter of a group has no hitbox), which also leaves the shape and the area as they are
     * @param tracks the keys of the values that change in time, by the name of the value; empty for an emitter that does not change
     */
    public record Emitter(String particle, String arguments, boolean burst, int count, int frequency, float chance, int start, boolean hitbox, Shape shape, float radius,
        Vec area, Vec offset, Vec velocity, float scatter, Map<String, List<Key>> tracks)
    {}
}
