package mchorse.bbs_mod.film.capture;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.function.IntPredicate;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * The particle packets of a heavy effect (a tornado of a plugin, a spiral) as one compact list of events, with no emitters and no tracks:
 * what each packet said, as the places relative to an anchor, the kind of particle as an index into a short table, and the push and spread
 * only when it has one. It is stored as one text (compressed, in base64) so it fits in any value of a form. Pure Java.
 */
public final class ParticleStream
{
    private static final int VERSION = 1;
    /** The places are kept in steps of this many to the block, which is finer than anything a packet is read at. */
    private static final float PLACE_STEPS = 1024F;
    private static final int HAS_PUSH = 1;
    /** The most kinds and events a stream may hold: a text that says more is not read. */
    private static final int LIMIT = 4_000_000;

    /** A particle with its arguments. */
    public record Kind(String particle, String arguments)
    {}

    /**
     * One packet.
     *
     * @param kind the index of its {@link Kind}
     * @param x    the place, relative to the anchor of the stream
     */
    public record Event(int tick, int kind, float x, float y, float z, float offsetX, float offsetY, float offsetZ, float speed, int count)
    {
        /** The particles one packet makes: the one of a packet with no count, or its count. */
        public int particles()
        {
            return this.count <= 0 ? 1 : this.count;
        }
    }

    private static final ParticleStream EMPTY = new ParticleStream(new ArrayList<>(), new Event[0]);

    private final List<Kind> kinds;
    private final Event[] events;

    private ParticleStream(List<Kind> kinds, Event[] events)
    {
        this.kinds = kinds;
        this.events = events;
    }

    public static ParticleStream empty()
    {
        return EMPTY;
    }

    /** Makes a stream of events, put in the order of their ticks (those of one tick keep their order). */
    public static ParticleStream of(List<Kind> kinds, List<Event> events)
    {
        List<Event> sorted = new ArrayList<>(events);

        sorted.sort(Comparator.comparingInt(Event::tick));

        return new ParticleStream(new ArrayList<>(kinds), sorted.toArray(new Event[0]));
    }

    public int size()
    {
        return this.events.length;
    }

    /** @return the stream without the events at the positions that {@code removed} says, and without the kinds no event uses any more */
    public ParticleStream without(IntPredicate removed)
    {
        int[] mapped = new int[this.kinds.size()];
        List<Kind> kinds = new ArrayList<>();
        List<Event> events = new ArrayList<>();

        Arrays.fill(mapped, -1);

        for (int i = 0; i < this.events.length; i++)
        {
            Event event = this.events[i];

            if (removed.test(i))
            {
                continue;
            }

            if (mapped[event.kind()] < 0)
            {
                mapped[event.kind()] = kinds.size();
                kinds.add(this.kinds.get(event.kind()));
            }

            events.add(new Event(event.tick(), mapped[event.kind()], event.x(), event.y(), event.z(), event.offsetX(), event.offsetY(), event.offsetZ(), event.speed(), event.count()));
        }

        return of(kinds, events);
    }

    public Event get(int index)
    {
        return this.events[index];
    }

    public List<Kind> kinds()
    {
        return this.kinds;
    }

    public int firstTick()
    {
        return this.events.length == 0 ? 0 : this.events[0].tick();
    }

    public int lastTick()
    {
        return this.events.length == 0 ? 0 : this.events[this.events.length - 1].tick();
    }

    /** @return how many events a kind has */
    public int countOf(int kind)
    {
        int count = 0;

        for (Event event : this.events)
        {
            count += event.kind() == kind ? 1 : 0;
        }

        return count;
    }

    /** @return the index of the first event at a tick or later, which is {@link #size()} when there is none */
    public int firstAt(int tick)
    {
        int low = 0;
        int high = this.events.length;

        while (low < high)
        {
            int middle = (low + high) >>> 1;

            if (this.events[middle].tick() < tick)
            {
                low = middle + 1;
            }
            else
            {
                high = middle;
            }
        }

        return low;
    }

    /** @return the text to store: the events compressed, in base64; empty for no events */
    public String toText()
    {
        if (this.events.length == 0)
        {
            return "";
        }

        try
        {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();

            try (DataOutputStream out = new DataOutputStream(new DeflaterOutputStream(bytes)))
            {
                this.write(out);
            }

            return Base64.getEncoder().encodeToString(bytes.toByteArray());
        }
        catch (IOException exception)
        {
            throw new IllegalStateException(exception);
        }
    }

    /** @return the stream that a text holds; an empty one for a text that is empty, or that is not a stream */
    public static ParticleStream parse(String text)
    {
        if (text == null || text.isEmpty())
        {
            return EMPTY;
        }

        try (DataInputStream in = new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(text)))))
        {
            return read(in);
        }
        catch (IOException | RuntimeException exception)
        {
            return EMPTY;
        }
    }

    private void write(DataOutputStream out) throws IOException
    {
        out.writeByte(VERSION);
        varint(out, this.kinds.size());

        for (Kind kind : this.kinds)
        {
            out.writeUTF(kind.particle());
            out.writeUTF(kind.arguments());
        }

        varint(out, this.events.length);

        int previous = this.events.length == 0 ? 0 : this.events[0].tick();

        varint(out, zigzag(previous));

        for (Event event : this.events)
        {
            boolean push = event.offsetX() != 0F || event.offsetY() != 0F || event.offsetZ() != 0F || event.speed() != 0F;

            varint(out, event.tick() - previous);
            varint(out, event.kind());
            varint(out, zigzag(Math.round(event.x() * PLACE_STEPS)));
            varint(out, zigzag(Math.round(event.y() * PLACE_STEPS)));
            varint(out, zigzag(Math.round(event.z() * PLACE_STEPS)));
            varint(out, Math.max(0, event.count()));
            out.writeByte(push ? HAS_PUSH : 0);

            if (push)
            {
                out.writeFloat(event.offsetX());
                out.writeFloat(event.offsetY());
                out.writeFloat(event.offsetZ());
                out.writeFloat(event.speed());
            }

            previous = event.tick();
        }
    }

    private static ParticleStream read(DataInputStream in) throws IOException
    {
        if (in.readUnsignedByte() != VERSION)
        {
            return EMPTY;
        }

        int kindCount = checked(unvarint(in));
        List<Kind> kinds = new ArrayList<>();

        for (int i = 0; i < kindCount; i++)
        {
            kinds.add(new Kind(in.readUTF(), in.readUTF()));
        }

        int eventCount = checked(unvarint(in));
        Event[] events = new Event[eventCount];
        int tick = unzigzag(unvarint(in));

        for (int i = 0; i < eventCount; i++)
        {
            tick += unvarint(in);

            int kind = unvarint(in);
            float x = unzigzag(unvarint(in)) / PLACE_STEPS;
            float y = unzigzag(unvarint(in)) / PLACE_STEPS;
            float z = unzigzag(unvarint(in)) / PLACE_STEPS;
            int count = unvarint(in);
            boolean push = (in.readUnsignedByte() & HAS_PUSH) != 0;
            float offsetX = push ? in.readFloat() : 0F;
            float offsetY = push ? in.readFloat() : 0F;
            float offsetZ = push ? in.readFloat() : 0F;
            float speed = push ? in.readFloat() : 0F;

            if (kind < 0 || kind >= kindCount)
            {
                throw new IOException("A kind that is not in the table");
            }

            events[i] = new Event(tick, kind, x, y, z, offsetX, offsetY, offsetZ, speed, count);
        }

        return new ParticleStream(kinds, events);
    }

    private static int checked(int count) throws IOException
    {
        if (count < 0 || count > LIMIT)
        {
            throw new IOException("A count that is too big");
        }

        return count;
    }

    private static int zigzag(int value)
    {
        return (value << 1) ^ (value >> 31);
    }

    private static int unzigzag(int value)
    {
        return (value >>> 1) ^ -(value & 1);
    }

    private static void varint(DataOutputStream out, int value) throws IOException
    {
        while ((value & ~0x7F) != 0)
        {
            out.writeByte((value & 0x7F) | 0x80);
            value >>>= 7;
        }

        out.writeByte(value);
    }

    private static int unvarint(DataInputStream in) throws IOException
    {
        int value = 0;
        int shift = 0;

        while (true)
        {
            int next = in.readUnsignedByte();

            value |= (next & 0x7F) << shift;

            if ((next & 0x80) == 0)
            {
                return value;
            }

            shift += 7;

            if (shift > 28)
            {
                throw new IOException("A number that is too long");
            }
        }
    }
}
