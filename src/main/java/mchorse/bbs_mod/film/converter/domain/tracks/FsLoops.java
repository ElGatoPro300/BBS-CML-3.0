package mchorse.bbs_mod.film.converter.domain.tracks;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.InterpolationMigration;
import mchorse.bbs_mod.utils.interps.Interpolations;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The loops of a channel, which repeat its keyframes from {@code start} to {@code source_end} until {@code end}. 3.0 has none, so
 * every pass gets keyframes of its own. The tick where a pass meets the next one belongs to the pass that ends there.
 */
public final class FsLoops
{
    private static final float SEAM = 0.001F;

    /** More keyframes than any film can have; the limit of the conversion stops it before. */
    private static final double TOO_MANY = 1.0E+6D;

    private final List<FsLoopKey> result = new ArrayList<>();
    private final List<FsLoopKey> keys;

    private FsLoops(List<FsLoopKey> keys)
    {
        this.keys = keys;
    }

    /** How far apart are two keyframes that BBS FS has at the same tick, one for each side of a jump: as little as a float allows. */
    public static float seam(float tick)
    {
        return Math.max(SEAM, 2F * Math.ulp(tick));
    }

    public static void expand(MapType channel, MigrationContext context)
    {
        List<Loop> loops = loops(channel.getList("loops"));

        channel.remove("loops");

        if (loops.isEmpty())
        {
            return;
        }

        List<FsLoopKey> keys = new ArrayList<>();

        for (BaseType key : channel.getList("keyframes"))
        {
            if (key instanceof MapType map)
            {
                keys.add(new FsLoopKey(map));
            }
        }

        keys.sort(Comparator.comparingDouble(FsLoopKey::tick));

        FsLoops expansion = new FsLoops(keys);
        ListType list = new ListType();

        expansion.expand(loops, context);
        FsLoopKey.link(expansion.result);
        expansion.result.forEach((key) -> list.add(key.key));
        channel.put("keyframes", list);
    }

    private static List<Loop> loops(ListType list)
    {
        List<Loop> loops = new ArrayList<>();

        for (BaseType entry : list)
        {
            if (entry instanceof MapType map)
            {
                Loop loop = new Loop(map.getFloat("start"), map.getFloat("source_end"), map.getFloat("end"));

                if (loop.sourceEnd > loop.start && loop.end >= loop.sourceEnd)
                {
                    loops.add(loop);
                }
            }
        }

        loops.sort(Comparator.comparingDouble(Loop::start));

        return loops;
    }

    /** Whether the way from a keyframe starts at its value, which some interpolations do not. */
    private static boolean startsAtValue(MapType key)
    {
        String interp = InterpolationMigration.id(key.get("interp"));

        return !interp.equals(FsMotion.STEP_TICK) && !interp.equals(Interpolations.BSPLINE.getKey());
    }

    private void expand(List<Loop> loops, MigrationContext context)
    {
        int index = 0;

        for (int i = 0; i < loops.size(); i++)
        {
            Loop loop = loops.get(i);
            int first = index;

            while (first < this.keys.size() && this.keys.get(first).tick() < loop.start)
            {
                first += 1;
            }

            int after = first;

            while (after < this.keys.size() && this.keys.get(after).tick() <= loop.sourceEnd)
            {
                after += 1;
            }

            if (first == after)
            {
                continue;
            }

            float end = after < this.keys.size() ? Math.min(loop.end, this.keys.get(after).tick()) : loop.end;

            end = i + 1 < loops.size() ? Math.min(end, loops.get(i + 1).start) : end;

            this.result.addAll(this.keys.subList(index, first));
            context.baked((int) Math.min(TOO_MANY, ((double) end - loop.start) / loop.period() * (after - first)));
            new Passes(loop, first, after, end).write();
            index = after;
        }

        this.result.addAll(this.keys.subList(index, this.keys.size()));
    }

    private record Loop(float start, float sourceEnd, float end)
    {
        private float period()
        {
            return this.sourceEnd - this.start;
        }

        private float tick(int pass)
        {
            return (float) (this.start + (double) pass * this.period());
        }
    }

    /** The keyframes of one loop, pass by pass. */
    private final class Passes
    {
        private final Loop loop;
        private final List<FsLoopKey> source;
        /** The keyframe after the loop, or null. */
        private final FsLoopKey next;
        private final float end;
        /** The last tick the loop can use: a keyframe at its end has that tick for itself. */
        private final float limit;
        /** The ticks of the keyframes of the first pass, whose fields the loop changes. */
        private final float[] ticks;
        private final int last;

        private FsLoopKey[] previous;
        private FsLoopKey[] current;

        /** @param end where the loop ends, which the next keyframe or the next loop can bring forward */
        private Passes(Loop loop, int first, int after, float end)
        {
            List<FsLoopKey> all = FsLoops.this.keys;

            this.loop = loop;
            this.source = new ArrayList<>();
            this.next = after < all.size() ? all.get(after) : null;
            this.end = end;
            this.limit = this.next != null && this.next.tick() <= end ? end - seam(end) : end;
            this.last = after - first - 1;
            this.ticks = new float[after - first];
            this.current = new FsLoopKey[after - first];

            for (int i = 0; i <= this.last; i++)
            {
                FsLoopKey key = all.get(first + i);

                this.current[i] = key;
                this.ticks[i] = key.tick();
                this.source.add(key.at(key.tick()));
            }
        }

        private void write()
        {
            this.enter();

            for (int pass = 1; this.loop.tick(pass) < this.end; pass++)
            {
                if (!this.repeat(this.loop.tick(pass)))
                {
                    this.leave();

                    return;
                }
            }

            FsLoopKey tail = this.tail();

            if (this.next != null && tail.tick() < this.end)
            {
                /* The last value stays until the end, and only then goes on to the next keyframe */
                FsLoopKey endpoint = tail.at(this.end).out(this.limit).flag(FsLoopKey.CLOSED);

                tail.flag(FsLoopKey.HOLD);
                FsLoops.this.result.add(endpoint);
            }
            else if (this.next != null)
            {
                this.close(tail);
            }

            this.leave();
        }

        /** Ends the loop at a keyframe that is right there. */
        private void close(FsLoopKey key)
        {
            key.out(Math.min(this.limit, key.key.getFloat(FsLoopKey.OUT, key.tick()))).flag(FsLoopKey.CLOSED);
            key.key.remove(FsLoopKey.LATE);
        }

        private FsLoopKey tail()
        {
            return FsLoops.this.result.get(FsLoops.this.result.size() - 1);
        }

        /** The first pass, which has the keyframes of the channel. */
        private void enter()
        {
            List<FsLoopKey> result = FsLoops.this.result;

            if (this.ticks[0] > this.loop.start && !result.isEmpty())
            {
                /* From the start of the loop on, nothing before it counts */
                FsLoopKey before = this.tail();
                FsLoopKey cut = this.source.get(0).at(this.ticks[0]);

                cut.key.putFloat(FsLoopKey.CUT, this.loop.start - seam(this.loop.start));
                before.post = this.last > 0 ? this.current[1] : this.next == null ? cut : this.next;
                this.current[0].pre = before;
                result.add(cut);
                result.add(this.source.get(0).at(this.loop.start).flag(FsLoopKey.HOLD));
            }

            for (int i = 0; i <= this.last; i++)
            {
                result.add(this.current[i]);
            }

            this.join(0F);
        }

        /** @return false when the loop ended in the pass */
        private boolean repeat(float start)
        {
            float offset = start - this.loop.start;
            FsLoopKey tail = this.tail();
            FsLoopKey before = this.before();

            this.previous = this.current;
            this.current = new FsLoopKey[this.previous.length];

            for (int i = 0; i <= this.last; i++)
            {
                float tick = this.ticks[i] + offset;

                if (i == 0 && this.isJoined())
                {
                    this.current[0] = this.merge(tail, offset);

                    continue;
                }

                if (i == 0)
                {
                    tail.flag(FsLoopKey.HOLD);

                    if (this.ticks[0] > this.loop.start)
                    {
                        FsLoops.this.result.add(this.source.get(0).at(start).out(start + seam(start)).flag(FsLoopKey.HOLD));
                    }
                }

                if (tick > this.end)
                {
                    this.stop(i, offset, before);

                    return false;
                }

                FsLoopKey key = this.source.get(i).later(offset);

                if (i == 0)
                {
                    key.pre = before == null ? key : before;

                    if (this.ticks[0] == this.loop.start)
                    {
                        key.out(tick + seam(tick));
                    }
                }

                this.current[i] = key;
                FsLoops.this.result.add(key);
            }

            this.join(offset);
            this.follow();

            return true;
        }

        /** The keyframe a pass has before its first one: the last one of the pass before that is not at the same place. */
        private FsLoopKey before()
        {
            for (int i = this.last; i >= 0; i--)
            {
                if (this.ticks[i] < this.ticks[0] + this.loop.period())
                {
                    return this.current[i];
                }
            }

            return null;
        }

        /** Whether the last keyframe of a pass and the first one of the next are one, as when nothing jumps between them. */
        private boolean isJoined()
        {
            MapType first = this.source.get(0).key;
            MapType last = this.source.get(this.last).key;

            return startsAtValue(first) && this.last > 0 && this.ticks[0] == this.loop.start && this.ticks[this.last] == this.loop.sourceEnd
                && first.get("value") != null && first.get("value").equals(last.get("value"));
        }

        /** Makes the last keyframe of a pass the first one of the next, with only its left handle left. */
        private FsLoopKey merge(FsLoopKey tail, float offset)
        {
            MapType first = this.source.get(0).later(offset).key;

            for (String field : new String[] {"interp", "duration", "motion_shift", "rx", "ry", FsLoopKey.LATE})
            {
                tail.key.remove(field);

                if (first.has(field))
                {
                    tail.key.put(field, first.get(field));
                }
            }

            return tail;
        }

        /** Gives the last segment of a pass the keyframe that comes after it, when that is not one of the next pass. */
        private void join(float offset)
        {
            if (this.last > 0 && this.following(offset) < 0)
            {
                this.current[this.last - 1].post = this.beyond(this.current[this.last], offset);
            }
        }

        /** The same when it is one of the next pass, which is the current one by now. */
        private void follow()
        {
            float offset = this.current[this.last].tick() - this.ticks[this.last] - this.loop.period();

            this.follow(offset);
        }

        private void follow(float offset)
        {
            int following = this.last > 0 ? this.following(offset) : -1;

            if (following >= 0 && this.current[following] != null)
            {
                this.previous[this.last - 1].post = this.current[following];
            }
        }

        /** The keyframe of the next pass that comes after the last segment of a pass, -1 when the loop ends before. */
        private int following(float offset)
        {
            for (int i = 0; i <= this.last; i++)
            {
                if (this.ticks[i] > this.ticks[this.last] - this.loop.period())
                {
                    float tick = this.ticks[i] + this.loop.period() + offset;

                    return tick <= this.end && (this.next == null || tick < this.next.tick()) ? i : -1;
                }
            }

            return -1;
        }

        /** The first keyframe after the loop that is later than the one a segment goes to. */
        private FsLoopKey beyond(FsLoopKey target, float offset)
        {
            for (FsLoopKey key : FsLoops.this.keys)
            {
                if (key.tick() > this.ticks[this.last] + offset && key.tick() > this.loop.sourceEnd)
                {
                    return key;
                }
            }

            return target;
        }

        /** Ends the loop in the middle of a pass, on the way to a keyframe. */
        private void stop(int index, float offset, FsLoopKey before)
        {
            FsLoopKey key = this.source.get(index).later(offset);

            this.follow(offset - this.loop.period());

            if (index > 0 && this.current[index - 1].tick() >= this.end)
            {
                FsLoopKey reached = this.current[index - 1];

                if (startsAtValue(reached.key))
                {
                    this.close(reached);

                    if (index > 1)
                    {
                        this.current[index - 2].post = key.flag(FsLoopKey.GHOST);
                        FsLoops.this.result.add(key);
                    }

                    return;
                }

                reached.out(this.limit - seam(this.limit));
            }

            if (index == 0)
            {
                /* Not even the first one is reached: its value was already there */
                key = this.source.get(0).at(this.end).out(this.limit).flag(FsLoopKey.CLOSED);
                key.pre = before == null ? key : before;
                FsLoops.this.result.add(key);

                return;
            }

            key.key.putFloat(FsLoopKey.CUT, this.limit);
            key.flag(FsLoopKey.CLOSED);
            FsLoops.this.result.add(key);

            if (index < this.last)
            {
                FsLoopKey ghost = this.source.get(index + 1).later(offset).flag(FsLoopKey.GHOST);

                this.current[index - 1].post = ghost;
                FsLoops.this.result.add(ghost);
            }
            else
            {
                this.current[index - 1].post = this.beyond(key, offset);
            }
        }

        /** Gives a keyframe right at the end the one before it: the end itself is not another place. */
        private void leave()
        {
            List<FsLoopKey> result = FsLoops.this.result;
            int tail = result.size() - 1;

            while (tail > 0 && result.get(tail).key.has(FsLoopKey.GHOST))
            {
                tail -= 1;
            }

            if (this.next != null && this.next.tick() <= this.end && tail > 0)
            {
                this.next.pre = result.get(tail - 1);
            }
        }
    }
}
