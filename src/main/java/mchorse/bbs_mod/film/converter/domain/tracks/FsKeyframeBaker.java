package mchorse.bbs_mod.film.converter.domain.tracks;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the segments 3.0 cannot play into one keyframe per tick: the ones with a moved middle, the ones that advance in steps and the
 * ones a loop leaves halfway. The others keep their keyframes, unless they are splines next to one of those: a spline looks at the
 * keyframes around it, and there would be new ones.
 */
public final class FsKeyframeBaker <T>
{
    private static final String SHIFT = "motion_shift";
    private static final List<String> FLAGS = List.of(
        FsLoopKey.OUT, FsLoopKey.CUT, FsLoopKey.LATE, FsLoopKey.HOLD, FsLoopKey.CLOSED, FsLoopKey.GHOST, FsLoopKey.PRE, FsLoopKey.POST
    );

    private final IKeyframeFactory<T> factory;
    private final List<Node> nodes = new ArrayList<>();

    private FsKeyframeBaker(IKeyframeFactory<T> factory)
    {
        this.factory = factory;
    }

    /** The channel can only have the values of 3.0 by now, and nothing may read it by ticks before. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void bake(MapType channel, MigrationContext context)
    {
        ListType keys = channel.getList("keyframes");

        if (!needed(keys))
        {
            return;
        }

        IKeyframeFactory factory = KeyframeFactories.FACTORIES.get(channel.getString("type"));

        /* What is between two anchors is more than a value a keyframe can have */
        if (factory == null || factory == KeyframeFactories.ANCHOR)
        {
            context.issue("approximation", SHIFT);
            channel.put("keyframes", simplify(keys));

            return;
        }

        channel.put("keyframes", new FsKeyframeBaker(factory).bake(keys, context));
    }

    private static boolean needed(ListType keys)
    {
        for (BaseType entry : keys)
        {
            if (entry instanceof MapType key && (key.has(SHIFT) || isStepped(key) || FLAGS.stream().anyMatch(key::has)))
            {
                return true;
            }
        }

        return false;
    }

    private static boolean isStepped(MapType key)
    {
        return FsMotion.read(key, 0F, 0F).isStepped();
    }

    /** The keyframe with only what 3.0 has. */
    private static MapType clean(MapType key, float tick)
    {
        MapType copy = key.copy().asMap();

        if (key.has(FsLoopKey.HOLD))
        {
            copy.putString("interp", Interpolations.CONST.getKey());
            copy.remove("duration");
        }
        else if (isStepped(key))
        {
            copy.remove("interp");
        }

        if (copy.has("duration"))
        {
            /* It still ends at the same tick */
            copy.putFloat("duration", copy.getFloat("duration") - (tick - key.getFloat("tick")));
        }

        copy.remove(SHIFT);
        FLAGS.forEach(copy::remove);
        copy.putFloat("tick", tick);

        return copy;
    }

    /** The keyframes alone, for the values that cannot be sampled. */
    private static ListType simplify(ListType keys)
    {
        ListType result = new ListType();

        for (BaseType entry : keys)
        {
            if (entry instanceof MapType key && !key.has(FsLoopKey.GHOST))
            {
                result.add(clean(key, key.getFloat(FsLoopKey.CUT, key.getFloat(FsLoopKey.OUT, key.getFloat("tick")))));
            }
        }

        return result;
    }

    private ListType bake(ListType keys, MigrationContext context)
    {
        for (int i = 0; i < keys.size(); i++)
        {
            this.nodes.add(new Node(keys.getMap(i)));
        }

        this.link();
        this.stops();

        this.segments();

        ListType result = new ListType();
        MapType waiting = null;
        float goal = 0F;

        for (Node node : this.nodes)
        {
            if (node.has(FsLoopKey.GHOST))
            {
                continue;
            }

            int index = result.size();

            if (node.baked)
            {
                this.sample(node, node.last != node && (node.last.baked || node.last.has(FsLoopKey.HOLD)), result, context);
            }
            else
            {
                result.add(clean(node.data, node.out));
            }

            /* The change before goes at its speed, though the keyframe it goes to had to make room for another one */
            if (waiting != null && result.getMap(index).getFloat("tick") != goal && !waiting.has("duration"))
            {
                waiting.putFloat("duration", goal - waiting.getFloat("tick"));
            }

            waiting = node.baked || node.has(FsLoopKey.HOLD) ? null : result.getMap(index);
            goal = node.next.target.getTick();
        }

        return result;
    }

    /** Finds the keyframes the segment that starts at each one needs. */
    private void link()
    {
        for (int i = 0; i < this.nodes.size(); i++)
        {
            Node node = this.nodes.get(i);

            int next = this.neighbour(i, 1);

            node.next = this.nodes.get(next);
            node.last = this.nodes.get(this.neighbour(i, -1));
            node.pre = node.last;
            node.post = this.nodes.get(this.neighbour(next, 1));
            node.odd = node.has(FsLoopKey.PRE) || node.has(FsLoopKey.POST) || node.has(FsLoopKey.CLOSED);

            if (node.has(FsLoopKey.PRE))
            {
                node.pre = this.nodes.get(i + node.data.getInt(FsLoopKey.PRE));
            }

            if (node.has(FsLoopKey.POST))
            {
                node.post = this.nodes.get(i + node.data.getInt(FsLoopKey.POST));
            }
        }
    }

    /** The next keyframe a segment can reach, the same one at the ends. */
    private int neighbour(int index, int direction)
    {
        for (int i = index + direction; i >= 0 && i < this.nodes.size(); i += direction)
        {
            if (!this.nodes.get(i).has(FsLoopKey.GHOST))
            {
                return i;
            }
        }

        return index;
    }

    /** Gives the segments that start where a loop stopped the value it had got to, in order: one can depend on another. */
    private void stops()
    {
        for (Node node : this.nodes)
        {
            if (node.next == node || !node.next.has(FsLoopKey.CUT))
            {
                continue;
            }

            Node stop = node.next;
            MapType data = node.data.copy().asMap();

            FLAGS.forEach(data::remove);

            for (String flag : new String[] {FsLoopKey.CUT, FsLoopKey.CLOSED})
            {
                if (stop.has(flag))
                {
                    data.put(flag, stop.data.get(flag));
                }
            }

            T value = this.value(node, stop.out);

            data.putFloat("tick", stop.out);
            data.put("value", this.factory.toData(value));
            stop.data = data;
            stop.start = this.keyframe(data);
        }
    }

    /** What the player reads of a keyframe; the steps are taken apart, over a straight line. */
    private Keyframe<T> keyframe(MapType key)
    {
        Keyframe<T> keyframe = new Keyframe<>("", this.factory);

        if (isStepped(key))
        {
            MapType straight = key.copy().asMap();

            straight.remove("interp");
            keyframe.fromData(straight);
        }
        else
        {
            keyframe.fromData(key);
        }

        return keyframe;
    }

    /** Finds the segments that need a keyframe per tick. */
    private void segments()
    {
        boolean changed = true;

        for (Node node : this.nodes)
        {
            /* The end of a loop right before a keyframe has no way to it left */
            node.still = node.next == node || node.has(FsLoopKey.GHOST) || node.has(FsLoopKey.HOLD)
                || node.has(FsLoopKey.CLOSED) && node.next.out - node.out < 2F * FsLoops.seam(node.next.out);

            if (!node.still)
            {
                FsMotion motion = node.motion();

                node.baked = motion.shift() != 0D || motion.isStepped() || node.next.has(FsLoopKey.CUT) || motion.isSpline() && node.odd;
            }
        }

        while (changed)
        {
            changed = false;

            for (Node node : this.nodes)
            {
                if (!node.baked && !node.still && node.motion().isSpline() && (node.last.baked || node.next.baked || node.pre.baked || node.post.baked))
                {
                    node.baked = true;
                    changed = true;
                }
            }
        }
    }

    /** @param apart whether nothing on the way to the keyframe needs its own value */
    private void sample(Node node, boolean apart, ListType result, MigrationContext context)
    {
        boolean stepped = node.motion().isStepped();
        boolean closed = node.has(FsLoopKey.CLOSED);
        BaseType value = this.factory.toData(this.value(node, node.start.getTick()));
        MapType key = clean(node.data, closed ? node.out + FsLoops.seam(node.out) : node.out);
        MapType samples = new MapType();

        samples.put("keyframes", new ListType());
        key.remove("interp");
        key.remove("duration");

        /* Some curves do not start at the value of their keyframe, which is the one the segment before goes to */
        if (!value.equals(this.factory.toData(node.start.getValue())) && (closed || !apart))
        {
            MapType target = clean(node.data, closed ? node.out : node.out - FsLoops.seam(node.out));

            target.putString("interp", Interpolations.CONST.getKey());
            target.remove("duration");
            result.add(target);
        }
        else
        {
            key.putFloat("tick", node.out);
        }

        key.put("value", value);
        FsChannels.sample(samples, key.getFloat("tick"), value);

        for (int tick = (int) Math.floor(node.start.getTick()) + 1; tick < node.next.out; tick++)
        {
            FsChannels.sample(samples, tick, this.factory.toData(this.value(node, tick)));
        }

        ListType list = samples.getList("keyframes");

        context.baked(list.size());

        for (int i = 0; i < list.size(); i++)
        {
            MapType sample = i == 0 ? key : list.getMap(i);

            if (stepped)
            {
                sample.putString("interp", Interpolations.CONST.getKey());
            }

            result.add(sample);
        }
    }

    private T value(Node node, float tick)
    {
        KeyframeSegment<T> segment = new KeyframeSegment<>();

        segment.a = node.start;
        segment.b = node.next.target;
        segment.preA = node.pre.start;
        segment.postB = node.post.target;
        segment.x = (float) node.motion().progress(tick, node.before(), node.after());

        return segment.createInterpolated();
    }

    /** A keyframe with the ones around the segment that starts at it; itself where there is none. */
    private final class Node
    {
        /** The keyframe as the segment that starts at it sees it: where a loop stops, not the one it was going to. */
        private MapType data;
        private Keyframe<T> start;
        private final MapType goal;
        private final Keyframe<T> target;
        private final float out;

        /** The keyframe before, which is not always the one a curve looks at. */
        private Node last;
        private Node pre;
        private Node next;
        private Node post;
        /** Whether a curve would see other keyframes around it in 3.0. */
        private boolean odd;
        /** Whether nothing changes from here to the next keyframe. */
        private boolean still;
        private boolean baked;

        private Node(MapType data)
        {
            this.data = data;
            this.goal = data;
            this.start = FsKeyframeBaker.this.keyframe(data);
            this.target = this.start;
            this.out = data.getFloat(FsLoopKey.CUT, data.getFloat(FsLoopKey.OUT, this.start.getTick()));
        }

        private boolean has(String flag)
        {
            return this.data.has(flag);
        }

        private FsMotion motion()
        {
            return FsMotion.read(this.data, this.start.getTick(), this.next.target.getTick());
        }

        private FsMotion before()
        {
            return this.pre == this ? null : FsMotion.read(this.pre.data, this.pre.start.getTick(), this.start.getTick());
        }

        /** The segment after; where a loop starts over with a jump, it is the one on the other side of it. */
        private FsMotion after()
        {
            Node other = this.next.next;
            boolean jump = this.next.has(FsLoopKey.HOLD) && other.next == this.post && !other.has(FsLoopKey.HOLD) && other.start.getTick() == this.next.target.getTick();

            return this.post == this.next ? null
                : FsMotion.read(jump ? other.data : this.next.goal, this.next.target.getTick(), this.post.target.getTick());
        }
    }
}
