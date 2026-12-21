package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;
import mchorse.bbs_mod.forms.forms.particlegroup.ValueParticleEmitters;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Writes what a take read from the particle packets as the emitters of a Particle group. A packet with no count is one particle at its
 * place with the push the packet gives it; one with a count is that many around its place, spread as the packet says: the gaussians the
 * game draws become an even spread of the same variance, which gives the same cloud. Pure Java.
 */
public final class PacketEmitterWriter
{
    private static final int SEED_RANGE = 1000001;

    private PacketEmitterWriter()
    {}

    /**
     * An emitter that was written.
     *
     * @param id    the id of the emitter in the group, which names its tracks
     * @param start the tick it starts at
     * @param last  the tick of its last packet, for a continuous one
     * @param path  the keys of its place, relative to the anchor, for an emitter that moved; empty for a still one
     * @param fires the ticks a pooled slot fires at, each at the place of its key in {@code path}; empty for any other emitter
     * @param smooth whether the keys of {@code path} go between one another with the smooth interpolation, which needs fewer of them on a curve
     */
    public record Written(String id, boolean continuous, int start, int last, List<PacketPathThinner.Key> path, List<Integer> fires, boolean smooth)
    {}

    /** @return the whole block the first packet is at, so the numbers of the emitters are short and the replay can be moved by hand */
    public static double[] anchor(List<PacketEmitterMerger.Emitter> emitters)
    {
        if (emitters.isEmpty())
        {
            return new double[3];
        }

        PacketParticleEvent first = emitters.get(0).event();

        return new double[] {Math.floor(first.x()), Math.floor(first.y()), Math.floor(first.z())};
    }

    /**
     * Adds the emitters to the group, as many entries as the particles of a tick need.
     *
     * @param anchor where the replay of the group is, which the places are relative to
     * @return what was written, in order
     */
    public static List<Written> write(ValueParticleEmitters group, List<PacketEmitterMerger.Emitter> emitters, double[] anchor)
    {
        List<Written> written = new ArrayList<>();
        Map<PacketEmitterMerger.Emitter, EmitterPool.Slot> pooled = new IdentityHashMap<>();
        Set<EmitterPool.Slot> done = Collections.newSetFromMap(new IdentityHashMap<>());
        int index = 0;

        /* A slot with one burst is an ordinary emitter; with more, the bursts are one emitter that goes from place to place */
        for (EmitterPool.Slot slot : EmitterPool.deal(emitters))
        {
            if (slot.bursts().size() > 1)
            {
                slot.bursts().forEach((burst) -> pooled.put(burst, slot));
            }
        }

        for (PacketEmitterMerger.Emitter emitter : emitters)
        {
            EmitterPool.Slot slot = pooled.get(emitter);

            if (slot != null)
            {
                if (done.add(slot))
                {
                    written.add(writeSlot(group, slot, anchor, index));
                    index += 1;
                }

                continue;
            }

            int left = emitter.particles();
            Path path = path(emitter, anchor);

            while (left > 0)
            {
                int count = Math.min(left, ParticleEmitterEntry.MAX_COUNT);
                ParticleEmitterEntry entry = group.addEntry();

                fill(entry, emitter, count, anchor);
                entry.seed.set(index % SEED_RANGE);
                written.add(new Written(entry.getId(), emitter.continuous(), emitter.start(), emitter.last(), path.keys(), List.of(), path.smooth()));

                left -= count;
                index += 1;
            }
        }

        return written;
    }

    /**
     * A slot that fires more than once: one continuous emitter that goes off every tick it is on. It is on only at the ticks of its bursts,
     * each at the place of its key; it goes from one place to the next while it is off, so its keys need no jump.
     */
    private static Written writeSlot(ValueParticleEmitters group, EmitterPool.Slot slot, double[] anchor, int index)
    {
        PacketEmitterMerger.Emitter first = slot.bursts().get(0);
        ParticleEmitterEntry entry = group.addEntry();
        List<PacketPathThinner.Key> places = new ArrayList<>();
        List<Integer> fires = new ArrayList<>();

        values(entry, first.event(), first.particles(), anchor);
        entry.start.set(first.start());
        entry.burst.set(false);
        entry.frequency.set(1);
        entry.seed.set(index % SEED_RANGE);

        for (PacketEmitterMerger.Emitter burst : slot.bursts())
        {
            PacketParticleEvent event = burst.event();

            places.add(new PacketPathThinner.Key(burst.start(), event.x() - anchor[0], event.y() - anchor[1], event.z() - anchor[2]));
            fires.add(burst.start());
        }

        return new Written(entry.getId(), true, first.start(), slot.last(), places, fires, false);
    }

    /** The keys of a path, and whether they go between one another with the smooth interpolation. */
    private record Path(List<PacketPathThinner.Key> keys, boolean smooth)
    {}

    /**
     * The thinned places of a moving emitter, relative to the anchor so they are the values of its offset tracks. The path is thinned for
     * straight lines and for a smooth curve, and the one with fewer keys is kept (the straight one when they are as many).
     */
    private static Path path(PacketEmitterMerger.Emitter emitter, double[] anchor)
    {
        if (!emitter.moving())
        {
            return new Path(new ArrayList<>(), false);
        }

        List<PacketPathThinner.Key> straight = PacketPathThinner.thin(emitter.path(), emitter.start(), emitter.frequency(), PacketPathThinner.TOLERANCE);
        List<PacketPathThinner.Key> curve = PacketPathThinner.thinSmooth(emitter.path(), emitter.start(), emitter.frequency(), PacketPathThinner.TOLERANCE, straight.size());
        boolean smooth = curve != null;
        List<PacketPathThinner.Key> relative = new ArrayList<>();

        for (PacketPathThinner.Key key : smooth ? curve : straight)
        {
            relative.add(new PacketPathThinner.Key(key.tick(), key.x() - anchor[0], key.y() - anchor[1], key.z() - anchor[2]));
        }

        return new Path(relative, smooth);
    }

    private static void fill(ParticleEmitterEntry entry, PacketEmitterMerger.Emitter emitter, int count, double[] anchor)
    {
        values(entry, emitter.event(), count, anchor);
        entry.start.set(emitter.start());
        entry.burst.set(!emitter.continuous());

        if (emitter.continuous())
        {
            entry.frequency.set(emitter.frequency());
        }
    }

    /**
     * Sets an entry to give the particles of one packet off once, at a tick: what a stream plays for each of its events.
     *
     * @param anchor where the places of the packet are relative to
     */
    public static void describeBurst(ParticleEmitterEntry entry, PacketParticleEvent event, int count, int tick, double[] anchor)
    {
        values(entry, event, count, anchor);
        entry.start.set(tick);
        entry.burst.set(true);
    }

    private static void values(ParticleEmitterEntry entry, PacketParticleEvent event, int count, double[] anchor)
    {
        boolean spread = event.count() > 0;
        float box = PacketParticleEvent.BOX_PER_SIGMA;

        entry.particle.set(event.particle());
        entry.arguments.set(event.arguments());
        entry.enabled.set(true);
        entry.count.set(count);
        entry.chance.set(1F);
        entry.shape.set(VanillaParticleForm.SHAPE_POINT);
        entry.radius.set(0F);
        entry.offsetX.set((float) (event.x() - anchor[0]));
        entry.offsetY.set((float) (event.y() - anchor[1]));
        entry.offsetZ.set((float) (event.z() - anchor[2]));

        /* The point shape gives an even spread around its place, as wide as the area on each axis */
        entry.areaX.set(spread ? Math.min(ParticleEmitterEntry.MAX_SIZE, Math.abs(event.offsetX()) * box) : 0F);
        entry.areaY.set(spread ? Math.min(ParticleEmitterEntry.MAX_SIZE, Math.abs(event.offsetY()) * box) : 0F);
        entry.areaZ.set(spread ? Math.min(ParticleEmitterEntry.MAX_SIZE, Math.abs(event.offsetZ()) * box) : 0F);

        /* One particle goes at the speed times the offsets; a spread one at a gaussian of the speed around nothing */
        entry.velocityX.set(spread ? 0F : event.speed() * event.offsetX());
        entry.velocityY.set(spread ? 0F : event.speed() * event.offsetY());
        entry.velocityZ.set(spread ? 0F : event.speed() * event.offsetZ());
        entry.scatter.set(spread ? Math.min(4F, Math.abs(event.speed()) * box) : 0F);
    }
}
