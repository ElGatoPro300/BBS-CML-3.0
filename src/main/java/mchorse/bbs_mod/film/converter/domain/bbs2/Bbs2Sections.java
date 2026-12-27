package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.InterpolationMigration;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * The repeated sections of BBS 2: a range of a channel that plays several times in a row, over whatever keyframes come after it,
 * and that can start each time from where the time before ended. 3.0 has nothing alike, so the repeats become keyframes.
 */
public final class Bbs2Sections
{
    private static final int MAX_REPEATS = 256;
    private static final String[] LEFT_HANDLES = {"lx", "ly", "lx_m", "ly_m"};

    /** The curves that look at the keyframes around their segment. */
    private static final Set<String> SPLINES = Set.of(
        Interpolations.CUBIC.getKey(), Interpolations.HERMITE.getKey(), Interpolations.BSPLINE.getKey(),
        Interpolations.AUTO.getKey(), Interpolations.AUTO_CLAMPED.getKey()
    );

    private static final Set<String> ANCHORED = Set.of(Interpolations.CUBIC.getKey(), Interpolations.BSPLINE.getKey());

    private final MapType channel;
    private final MigrationContext context;
    private final float start;
    private final float duration;
    private final int repeats;
    private final boolean accumulate;

    /** The keyframes before the section, the ones it repeats and the ones after its last repeat. */
    private final List<MapType> before = new ArrayList<>();
    private final List<MapType> source = new ArrayList<>();
    private final List<MapType> after = new ArrayList<>();
    private final List<MapType> result = new ArrayList<>();

    /** The channel as it is before the repeats, and with only the keyframes of the section. */
    private KeyframeChannel<Object> whole;
    private KeyframeChannel<Object> alone;
    /** The channel with a copy of the keyframes for every repeat, for the curves that go through them. The joints have one keyframe. */
    private KeyframeChannel<Object> copied;
    private IKeyframeFactory<Object> factory;
    /** The first keyframe after the last repeat. */
    private MapType next;

    /**
     * Turns the repeats of a channel into keyframes.
     *
     * @param channel  the channel, with only what 3.0 can play
     * @param sections every section of the place the channel is in
     * @param id       the name the sections know the channel by
     */
    public static void expand(MapType channel, List<MapType> sections, String id, MigrationContext context)
    {
        List<MapType> own = new ArrayList<>();
        float end = Float.NEGATIVE_INFINITY;

        for (MapType section : sections)
        {
            if (hasChannel(section, id) && section.getFloat("duration", 1F) > 0F && section.getInt("repeats", 2) > 1)
            {
                own.add(section);
            }
        }

        own.sort(Comparator.comparingDouble((section) -> section.getFloat("start")));

        for (MapType section : own)
        {
            Bbs2Sections expansion = new Bbs2Sections(channel, section, context);

            if (expansion.start < end)
            {
                context.issue("approximation", "sections.overlap");
            }
            else if (!channel.getList("keyframes").isEmpty())
            {
                expansion.expand();
                end = expansion.outputEnd();
            }
        }
    }

    /** The sections of a list, without the entries that are not one. */
    public static List<MapType> read(BaseType data)
    {
        List<MapType> sections = new ArrayList<>();

        if (data instanceof ListType list)
        {
            for (BaseType entry : list)
            {
                if (entry instanceof MapType section)
                {
                    sections.add(section);
                }
            }
        }

        return sections;
    }

    private static boolean hasChannel(MapType section, String id)
    {
        for (BaseType entry : section.getList("channels"))
        {
            if (entry.isString() && entry.asString().equals(id))
            {
                return true;
            }
        }

        return false;
    }

    private static boolean isSpline(MapType key)
    {
        return SPLINES.contains(InterpolationMigration.id(key.get("interp")));
    }

    /** Whether every repeat keeps the curve of the first one, with what there is around that one, when the section advances. */
    private static boolean isAnchored(MapType key)
    {
        return ANCHORED.contains(InterpolationMigration.id(key.get("interp")));
    }

    private static boolean isHold(MapType key)
    {
        return InterpolationMigration.id(key.get("interp")).equals(Interpolations.CONST.getKey());
    }

    private static float tick(MapType key)
    {
        return key.getFloat("tick");
    }

    private static float component(BaseType transform, String vector, int index)
    {
        return transform instanceof MapType map ? map.getList(vector).getFloat(index) : 0F;
    }

    private static float advance(float value, float first, float last, int loop)
    {
        return value == first ? last + (loop - 1) * (last - first) : value + loop * (last - first);
    }

    private Bbs2Sections(MapType channel, MapType section, MigrationContext context)
    {
        this.channel = channel;
        this.context = context;
        this.start = section.getFloat("start");
        this.duration = section.getFloat("duration", 1F);
        this.repeats = MathUtils.clamp(section.getInt("repeats", 2), 1, MAX_REPEATS);
        this.accumulate = section.getBool("accumulate", true);
    }

    private float loopStart(int loop)
    {
        return this.start + this.duration * loop;
    }

    private float outputEnd()
    {
        return this.loopStart(this.repeats);
    }

    private void expand()
    {
        List<MapType> keys = new ArrayList<>();

        for (BaseType entry : this.channel.getList("keyframes"))
        {
            if (entry instanceof MapType key)
            {
                keys.add(key);
            }
        }

        keys.sort(Comparator.comparingDouble(Bbs2Sections::tick));

        for (MapType key : keys)
        {
            float tick = tick(key);

            if (tick < this.start)
            {
                this.before.add(key);
            }
            else if (tick <= this.loopStart(1))
            {
                this.source.add(key);
            }
            else if (tick >= this.outputEnd())
            {
                this.after.add(key);
            }
        }

        boolean stepped = Bbs2Values.isStepped(this.channel);
        boolean sampled = !stepped && this.read(keys);

        this.result.addAll(this.before);

        if (this.isExact())
        {
            this.repeat();
        }
        else if (sampled || stepped)
        {
            this.sample(keys, stepped);
        }
        else
        {
            this.context.issue("approximation", "sections");
            this.repeat();
        }

        this.result.addAll(this.after);

        ListType list = new ListType();

        this.result.forEach(list::add);
        this.channel.put("keyframes", list);
    }

    /** Prepares the channels to sample; the values of some types cannot be. */
    @SuppressWarnings("unchecked")
    private boolean read(List<MapType> keys)
    {
        this.factory = KeyframeFactories.FACTORIES.get(this.channel.getString("type"));

        if (this.factory == null || (IKeyframeFactory<?>) this.factory == KeyframeFactories.ANCHOR)
        {
            return false;
        }

        this.whole = this.read(keys, this.factory);
        this.alone = this.read(this.source, this.factory);

        return true;
    }

    private KeyframeChannel<Object> read(List<MapType> keys, IKeyframeFactory<Object> factory)
    {
        KeyframeChannel<Object> channel = new KeyframeChannel<>("", factory);
        MapType data = new MapType();
        ListType list = new ListType();

        keys.forEach(list::add);
        data.putString("type", this.channel.getString("type"));
        data.put("keyframes", list);

        if (!list.isEmpty())
        {
            channel.fromData(data);
        }

        return channel;
    }

    /** Whether copies of the keyframes say all there is to say: there is one at each end, and no curve sees other ones. */
    private boolean isExact()
    {
        int size = this.source.size();

        if (size < 2 || tick(this.source.get(0)) != this.start || tick(this.source.get(size - 1)) != this.loopStart(1))
        {
            return false;
        }

        MapType start = this.source.get(0).copy().asMap();

        this.offset(start, 1);

        if (start.get("value").equals(this.source.get(size - 1).get("value")))
        {
            return this.source.stream().noneMatch(this.accumulate ? Bbs2Sections::isAnchored : Bbs2Sections::isSpline);
        }

        /* A repeat that starts at another value has two keyframes at its joint, and the curves would see both */
        boolean seen = size == 2 && !this.before.isEmpty() && isSpline(this.before.get(this.before.size() - 1));

        return !seen && this.source.stream().noneMatch(Bbs2Sections::isSpline);
    }

    private void repeat()
    {
        this.repeat(this.result);
        this.end();

        if (this.next != null && isAnchored(this.next))
        {
            this.follow();
        }
    }

    private void repeat(List<MapType> result)
    {
        this.source.forEach((key) -> result.add(key.copy().asMap()));

        for (int loop = 1; loop < this.repeats; loop++)
        {
            for (MapType key : this.source)
            {
                MapType copy = key.copy().asMap();
                float tick = tick(key);

                tick = tick == this.start ? this.loopStart(loop) : tick == this.loopStart(1) ? this.loopStart(loop + 1) : tick + loop * this.duration;
                copy.putFloat("tick", tick);
                this.offset(copy, loop);
                this.join(result, copy);
            }
        }
    }

    /** Adds the keyframe a repeat starts with, where the repeat before may end with another value. */
    private void join(List<MapType> result, MapType key)
    {
        MapType last = result.isEmpty() ? null : result.get(result.size() - 1);

        if (last != null && tick(last) == tick(key))
        {
            if (last.get("value").equals(key.get("value")))
            {
                result.remove(result.size() - 1);
                this.handles(last, key);
            }
            else
            {
                last.putFloat("tick", Math.nextDown(tick(key)));
            }
        }

        result.add(key);
    }

    private KeyframeChannel<Object> copies()
    {
        List<MapType> copies = new ArrayList<>(this.before);
        boolean closed = this.source.size() > 1 && tick(this.source.get(0)) == this.start;

        for (int loop = 0; loop < this.repeats; loop++)
        {
            for (MapType key : this.source)
            {
                /* At a joint, the start of a repeat is the one the curves go through */
                if (loop < this.repeats - 1 && closed && tick(key) == this.loopStart(1))
                {
                    continue;
                }

                MapType copy = key.copy().asMap();

                copy.putFloat("tick", tick(key) + loop * this.duration);
                this.offset(copy, loop);
                copies.add(copy);
            }
        }

        copies.addAll(this.after);

        return this.read(copies, this.factory);
    }

    /** Where the last repeat ends right at a keyframe, the way goes on from that one. */
    private void end()
    {
        this.next = this.after.isEmpty() ? null : this.after.get(0);

        if (!this.after.isEmpty() && tick(this.after.get(0)) == this.outputEnd() && !this.result.isEmpty())
        {
            MapType next = this.after.remove(0);

            if (tick(this.result.get(this.result.size() - 1)) == tick(next))
            {
                this.join(this.result, next);
            }
            else
            {
                this.result.add(next);
            }
        }
    }

    /** The way a segment arrives to its end is kept in the keyframe it goes to. */
    private void handles(MapType from, MapType to)
    {
        for (String handle : LEFT_HANDLES)
        {
            to.remove(handle);

            if (from.has(handle))
            {
                to.put(handle, from.get(handle).copy());
            }
        }
    }

    /** Moves the value of a keyframe by what the section advances each time. */
    private void offset(MapType key, int loop)
    {
        if (this.accumulate && loop > 0 && this.source.size() > 1)
        {
            BaseType first = this.source.get(0).get("value");
            BaseType last = this.source.get(this.source.size() - 1).get("value");
            BaseType value = this.offset(key.get("value"), first, last, loop);

            if (value != null)
            {
                key.put("value", value);
            }
        }
    }

    private BaseType offset(BaseType value, BaseType first, BaseType last, int loop)
    {
        String type = this.channel.getString("type");

        if (type.equals("transform") || type.equals("pose_transform"))
        {
            MapType transform = value instanceof MapType map ? map.copy().asMap() : new MapType();

            for (String vector : new String[] {"t", "r"})
            {
                ListType list = new ListType();

                for (int i = 0; i < 3; i++)
                {
                    float from = component(first, vector, i);
                    float to = component(last, vector, i);

                    list.addFloat(advance(component(value, vector, i), from, to, loop));
                }

                transform.put(vector, list);
            }

            if (!transform.has("s"))
            {
                ListType scale = new ListType();

                scale.addFloat(1F);
                scale.addFloat(1F);
                scale.addFloat(1F);
                transform.put("s", scale);
            }

            return transform;
        }

        if (Bbs2Values.isStepped(this.channel) || value == null || !value.isNumeric() || !first.isNumeric() || !last.isNumeric() || type.equals("color"))
        {
            return null;
        }

        if (type.equals("integer"))
        {
            return new IntType(value.asNumeric().intValue() + loop * (last.asNumeric().intValue() - first.asNumeric().intValue()));
        }

        double number = value.asNumeric().doubleValue();
        double from = first.asNumeric().doubleValue();
        double to = last.asNumeric().doubleValue();

        /* The start of a repeat is, to the last digit, the end of the one before */
        return new DoubleType(number == from ? to + (loop - 1) * (to - from) : number + loop * (to - from));
    }

    /** Writes the section value by value, from the keyframe before it when nothing marks its start. */
    private void sample(List<MapType> keys, boolean stepped)
    {
        int size = this.result.size();

        if (!stepped)
        {
            this.copied = this.copies();
        }

        this.arrive(keys);

        for (int loop = 0; loop < this.repeats; loop++)
        {
            for (float tick : this.ticks())
            {
                boolean end = tick == this.loopStart(1);
                MapType key = this.key(keys, tick, loop, stepped);

                key.putFloat("tick", end ? this.loopStart(loop + 1) : tick == this.start ? this.loopStart(loop) : tick + loop * this.duration);

                if (loop == 0 && !this.source.isEmpty() && tick == tick(this.source.get(0)))
                {
                    this.handles(this.source.get(0), key);
                }

                if (tick == this.start && loop > 0)
                {
                    this.join(this.result, key);
                }
                else
                {
                    this.add(key);
                }
            }
        }

        this.leave(stepped);
        this.gap();
        this.end();
        this.follow();
        this.context.baked(this.result.size() - size);
    }

    /**
     * Writes the way to the section value by value when nothing marks its start, and the curves before it that would see the new
     * keyframes.
     */
    private void arrive(List<MapType> keys)
    {
        boolean marked = !this.source.isEmpty() && tick(this.source.get(0)) == this.start;
        int from = this.before.size();

        if (from > 0 && !marked && !isHold(this.before.get(from - 1)))
        {
            from -= 1;
        }

        while (from > 0 && isSpline(this.before.get(from - 1)) && (from < this.before.size() || marked))
        {
            from -= 1;
        }

        List<MapType> curves = new ArrayList<>(this.before.subList(from, this.before.size()));

        this.result.removeAll(curves);
        this.before.removeAll(curves);

        for (int i = 0; i < curves.size(); i++)
        {
            MapType key = curves.get(i).copy().asMap();
            float end = i + 1 < curves.size() ? tick(curves.get(i + 1)) : this.start;

            key.remove("interp");
            key.remove("duration");
            this.result.add(key);

            for (int tick = (int) Math.floor(tick(key)) + 1; tick < end; tick++)
            {
                this.result.add(this.key(keys, tick, 0, false));
            }
        }
    }

    /** Writes the curve that leaves the last repeat value by value: it would see the new keyframes. */
    private void gap()
    {
        MapType last = this.result.get(this.result.size() - 1);

        if (!isSpline(last) || this.after.isEmpty() || tick(this.after.get(0)) <= tick(last))
        {
            return;
        }

        float end = tick(this.after.get(0));

        /* One of these only sees its two ends there */
        this.write(last, end, isAnchored(last) ? this.read(List.of(last.copy().asMap(), this.after.get(0)), this.factory) : this.copied);
    }

    /** The same with the curves after the section, which see each other's keyframes. */
    private void follow()
    {
        if (this.after.isEmpty() || this.next == null || this.whole == null)
        {
            return;
        }

        if (this.after.get(0) == this.next)
        {
            this.result.add(this.after.remove(0));
        }

        KeyframeChannel<Object> channel = this.copied == null ? this.copies() : this.copied;
        MapType key = this.next;

        while (!this.after.isEmpty() && isSpline(key))
        {
            MapType following = this.after.remove(0);

            this.write(key, tick(following), isAnchored(key) ? this.whole : channel);
            this.result.add(following);
            key = following;
        }
    }

    private void write(MapType key, float end, KeyframeChannel<Object> channel)
    {
        key.remove("interp");
        key.remove("duration");

        for (int tick = (int) Math.floor(tick(key)) + 1; tick < end; tick++)
        {
            MapType next = new MapType();

            next.putFloat("tick", tick);
            next.put("value", this.factory.toData(channel.interpolate(tick)));
            this.result.add(next);
        }
    }

    /** The ticks of the section that need a value: the whole ones, the ends and the ones with a keyframe. */
    private Set<Float> ticks()
    {
        Set<Float> ticks = new TreeSet<>();

        ticks.add(this.start);
        ticks.add(this.loopStart(1));
        this.source.forEach((key) -> ticks.add(tick(key)));

        for (int tick = (int) Math.floor(this.start) + 1; tick < this.loopStart(1); tick++)
        {
            ticks.add((float) tick);
        }

        return ticks;
    }

    /** After the last repeat the channel goes to the next keyframe the way it left the last one of the section. */
    private void leave(boolean stepped)
    {
        MapType last = this.result.get(this.result.size() - 1);

        if (this.source.isEmpty() || stepped)
        {
            last.putString("interp", Interpolations.CONST.getKey());

            return;
        }

        MapType copy = this.source.get(this.source.size() - 1).copy().asMap();

        copy.put("value", last.get("value"));
        copy.put("tick", last.get("tick"));
        this.handles(last, copy);
        this.result.set(this.result.size() - 1, copy);
    }

    private MapType key(List<MapType> keys, float tick, int loop, boolean stepped)
    {
        MapType key = new MapType();
        MapType active = keys.get(0);

        for (MapType candidate : keys)
        {
            active = tick(candidate) <= tick ? candidate : active;
        }

        key.putFloat("tick", tick);

        if (stepped)
        {
            key.put("value", active.get("value").copy());
        }
        else
        {
            float last = this.source.isEmpty() ? this.start : tick(this.source.get(this.source.size() - 1));
            boolean curved = isSpline(active) && !isAnchored(active);

            if (curved && tick < last && (this.accumulate ? loop == 0 || tick(active) >= this.start : tick(active) < this.start && loop == 0))
            {
                key.put("value", this.factory.toData(this.copied.interpolate(tick + loop * this.duration)));
            }
            else
            {
                boolean alone = curved && !this.accumulate && this.source.size() > 1 && tick(active) >= this.start && tick <= last;

                key.put("value", this.factory.toData((alone ? this.alone : this.whole).interpolate(tick)));
                this.offset(key, loop);
            }
        }

        if (stepped || isHold(active))
        {
            key.putString("interp", Interpolations.CONST.getKey());
        }

        return key;
    }

    /** A value that stays only takes its two ends. */
    private void add(MapType key)
    {
        int size = this.result.size();

        if (size > this.before.size() + 1)
        {
            MapType last = this.result.get(size - 1);
            BaseType value = key.get("value");

            if (value.equals(last.get("value")) && value.equals(this.result.get(size - 2).get("value")) && isHold(last) == isHold(key))
            {
                last.put("tick", key.get("tick"));

                return;
            }
        }

        this.result.add(key);
    }
}
