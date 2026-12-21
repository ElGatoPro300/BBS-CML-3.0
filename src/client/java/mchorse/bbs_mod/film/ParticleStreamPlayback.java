package mchorse.bbs_mod.film;

import mchorse.bbs_mod.film.capture.PacketEmitterWriter;
import mchorse.bbs_mod.film.capture.PacketParticleEvent;
import mchorse.bbs_mod.film.capture.ParticleStream;
import mchorse.bbs_mod.film.capture.ParticleTypeFilter;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.ParticleStreamForm;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleGroupSettings;
import mchorse.bbs_mod.forms.particles.SeededParticleSet;
import mchorse.bbs_mod.forms.renderers.particleeffects.ParticleEffectsEmitting;

import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What a Particle stream gives off at one tick of a film: the particles of the packets it holds for that tick, each as the burst that the
 * game would have made, so the same tick shows the same particles whenever it is reached. The text of a stream is read once, and again
 * when it changes. It is played by {@link ParticleGroupPlayback}, which owns the particles and the ticks made again behind a jump.
 */
final class ParticleStreamPlayback
{
    private static final double[] NO_ANCHOR = new double[3];

    /** A stream read from its text, with the types it plays. */
    private record Read(String text, ParticleStream stream, String types, Set<String> accepted)
    {}

    private final Map<ParticleStreamForm, Read> reads = new IdentityHashMap<>();
    /** The entry that describes one packet at a time to the engine, so a stream does not make an object for each. */
    private final ParticleEmitterEntry scratch = new ParticleEmitterEntry("stream");

    void clear()
    {
        this.reads.clear();
    }

    /** What the stream gives off at {@code tick}, from where its form is then. */
    void step(SeededParticleSet set, ParticleStreamForm form, BaseFilmController controller, Replay replay, IEntity holder, int target, int tick)
    {
        int source = tick - form.shift.get();
        int to = form.to.get();

        if (source < form.from.get() || to > 0 && source > to)
        {
            return;
        }

        Read read = this.read(form);
        ParticleStream stream = read.stream();
        int index = stream.firstAt(source);

        if (index >= stream.size() || stream.get(index).tick() != source)
        {
            return;
        }

        Vector3f origin = ParticleEffectsEmitting.formOrigin(form, holder, 1F);
        Vector3d place = ParticleEffectsPlayback.placeAt(controller, replay, holder, tick - target).add(origin.x, origin.y, origin.z);

        for (; index < stream.size() && stream.get(index).tick() == source; index++)
        {
            ParticleStream.Event event = stream.get(index);
            ParticleStream.Kind kind = stream.kinds().get(event.kind());

            if (ParticleTypeFilter.accepts(read.accepted(), kind.particle()))
            {
                this.emit(set, form, kind, event, index, tick, place);
            }
        }
    }

    /** One packet: as many particles as it says, in the entries an emitter can hold. */
    private void emit(SeededParticleSet set, ParticleStreamForm form, ParticleStream.Kind kind, ParticleStream.Event event, int index, int tick, Vector3d place)
    {
        PacketParticleEvent packet = new PacketParticleEvent(kind.particle(), kind.arguments(), event.x(), event.y(), event.z(),
            event.offsetX(), event.offsetY(), event.offsetZ(), event.speed(), event.count());
        int left = event.particles();
        int chunk = 0;

        while (left > 0)
        {
            int count = Math.min(left, ParticleEmitterEntry.MAX_COUNT);

            PacketEmitterWriter.describeBurst(this.scratch, packet, count, tick, NO_ANCHOR);
            this.scratch.seed.set(index % 1_000_001);

            ParticleGroupSettings.Resolved resolved = ParticleGroupSettings.resolve(this.scratch, null);

            ParticleEffectsEmitting.emit(set, resolved.settings(), "stream/" + index + "/" + chunk, form, tick, resolved.start(), List.of(place), false, true, (particle) -> {});

            left -= count;
            chunk += 1;
        }
    }

    private Read read(ParticleStreamForm form)
    {
        String text = form.events.get();
        String types = form.types.get();
        Read read = this.reads.get(form);

        if (read == null || read.text() != text && !read.text().equals(text) || !read.types().equals(types))
        {
            ParticleStream stream = read != null && read.text().equals(text) ? read.stream() : ParticleStream.parse(text);

            read = new Read(text, stream, types, ParticleTypeFilter.parse(types));
            this.reads.put(form, read);
        }

        return read;
    }
}
