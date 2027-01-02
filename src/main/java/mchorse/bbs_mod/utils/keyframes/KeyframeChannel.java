package mchorse.bbs_mod.utils.keyframes;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackValue;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueList;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenBridge;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;

import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/**
 * Keyframe channel
 *
 * This class is responsible for storing individual keyframes and also
 * interpolating between them.
 */
public class KeyframeChannel <T> extends ValueList<Keyframe<T>>
{
    private IKeyframeFactory<T> factory;

    public KeyframeChannel(String id, IKeyframeFactory<T> factory)
    {
        super(id);

        this.factory = factory;
    }

    public IKeyframeFactory<T> getFactory()
    {
        return this.factory;
    }

    /* Read only */

    public double getLength()
    {
        return this.list.isEmpty() ? 0 : (int) this.list.get(this.list.size() - 1).getTick();
    }

    public boolean isEmpty()
    {
        return this.list.isEmpty();
    }

    public List<Keyframe<T>> getKeyframes()
    {
        return Collections.unmodifiableList(this.list);
    }

    public boolean has(int index)
    {
        return index >= 0 && index < this.list.size();
    }

    public Keyframe<T> get(int index)
    {
        return this.has(index) ? this.list.get(index) : null;
    }

    public KeyframeSegment<T> find(float ticks)
    {
        KeyframeSegment<T> segment = this.findSegment(ticks);

        if (segment == null)
        {
            return null;
        }

        segment.setup(ticks);

        return segment;
    }

    public T interpolate(float ticks)
    {
        T orDefault = null;

        if (this.factory == KeyframeFactories.FLOAT) orDefault = (T) Float.valueOf(0F);
        else if (this.factory == KeyframeFactories.DOUBLE) orDefault = (T) Double.valueOf(0D);
        else if (this.factory == KeyframeFactories.INTEGER) orDefault = (T) Integer.valueOf(0);

        return this.interpolate(ticks, orDefault);
    }

    public T interpolate(float ticks, T orDefault)
    {
        KeyframeSegment<T> segment = this.findSegment(ticks);

        if (segment == null)
        {
            return orDefault;
        }

        segment.setup(ticks);

        return segment.createInterpolated();
    }

    /**
     * Find a keyframe segment at given ticks
     */
    public KeyframeSegment<T> findSegment(float ticks)
    {
        /* No keyframes, no values */
        if (this.list.isEmpty())
        {
            return null;
        }

        /* Check whether given ticks are outside keyframe channel's range */
        Keyframe<T> prev = this.list.get(0);
        int size = this.list.size();

        if (size == 1 || ticks < prev.getTick())
        {
            return new KeyframeSegment<>(prev, prev);
        }

        Keyframe<T> last = this.list.get(size - 1);

        if (ticks >= last.getTick())
        {
            return new KeyframeSegment<>(last, last);
        }

        /* Use binary search to find the proper segment */
        int low = 0;
        int high = size - 1;

        while (low <= high)
        {
            int mid = low + (high - low) / 2;

            if (this.list.get(mid).getTick() < ticks)
            {
                low = mid + 1;
            }
            else
            {
                high = mid - 1;
            }
        }

        Keyframe<T> b = this.list.get(low);

        if (b.getTick() == ticks && low < size - 1)
        {
            low += 1;
            b = this.list.get(low);
        }

        Keyframe<T> a = low - 1 >= 0 ? this.list.get(low - 1) : b;
        KeyframeSegment<T> segment = new KeyframeSegment<>(a, b);

        segment.setup(ticks);

        return segment;
    }

    /* Write only */

    public void removeAll()
    {
        this.removeAll(true);
    }

    /**
     * @param notify when false, mutates without Value pre/post notify (for
     *               batching inside {@code cacheKeyframes}/{@code submitKeyframes}).
     */
    public void removeAll(boolean notify)
    {
        if (this.list.isEmpty())
        {
            return;
        }

        if (notify)
        {
            this.preNotify();
        }

        this.list.clear();
        this.sync();

        if (notify)
        {
            this.postNotify();
        }
    }

    public void remove(int index)
    {
        this.remove(index, true);
    }

    /**
     * @param notify when false, mutates without Value pre/post notify (for
     *               batching inside {@code cacheKeyframes}/{@code submitKeyframes}
     *               so mid-coalesce removes cannot poison undo oldValue).
     */
    public void remove(int index, boolean notify)
    {
        if (index < 0 || index > this.list.size() - 1)
        {
            return;
        }

        if (notify)
        {
            this.preNotify();
        }

        this.list.remove(index);
        this.sync();

        if (notify)
        {
            this.postNotify();
        }
    }

    /**
     * Remove the keyframes at the given tick and every later one
     */
    public void removeFrom(float tick)
    {
        this.preNotify();
        this.list.removeIf((next) -> next.getTick() >= tick);
        this.sync();
        this.postNotify();
    }

    /**
     * Remove the keyframes at the given tick and every later one whose value matches; a null
     * test removes all of them. A null value never matches.
     */
    public void removeFrom(float tick, Predicate<T> match)
    {
        if (match == null)
        {
            this.removeFrom(tick);

            return;
        }

        this.preNotify();
        this.list.removeIf((next) -> next.getTick() >= tick && next.getValue() != null && match.test(next.getValue()));
        this.sync();
        this.postNotify();
    }

    /** The last keyframe at or before the tick, or null. The list is in order, so this reads it from its end, where a take writes. */
    public Keyframe<T> findAtOrBefore(float tick)
    {
        for (int i = this.list.size() - 1; i >= 0; i--)
        {
            if (this.list.get(i).getTick() <= tick)
            {
                return this.list.get(i);
            }
        }

        return null;
    }

    /**
     * Inserts a keyframe only when the value is not the one the channel already has at the tick. When the value changes
     * after a gap of more than one tick, a keyframe that holds the previous value is put on the tick before, so the line
     * between the keyframes is the one that writing every tick (and thinning the channel afterwards) would have left.
     *
     * @return the index of the keyframe that was written, or -1 when nothing was
     */
    public int insertIfChanged(float tick, T value)
    {
        Keyframe<T> previous = this.findAtOrBefore(tick);

        if (previous == null)
        {
            return this.insert(tick, value);
        }

        if (this.factory.compare(previous.getValue(), value))
        {
            /* The same tick written again takes the new value, as insert does */
            return previous.getTick() == tick ? this.insert(tick, value) : -1;
        }

        if (tick > previous.getTick() + 1F)
        {
            this.insert(tick - 1F, this.factory.copy(previous.getValue()));
        }

        return this.insert(tick, value);
    }

    /**
     * Same as {@link #insertIfChanged}, but a number that goes on along the line of the last two keyframes (the same
     * step as before) moves the last keyframe to this tick instead of adding one, so a run of values that change by
     * the same step is kept as the keyframe where it starts and the one where it ends. Only for the capture of the
     * mobs: the recording of the player keeps using {@link #insertIfChanged}.
     *
     * @return the index of the keyframe that was written, or -1 when nothing was
     */
    public int insertLinear(float tick, T value)
    {
        if (this.canExtendLine(tick, value))
        {
            this.extendLine(tick, value);

            return this.list.size() - 1;
        }

        return this.insertIfChanged(tick, value);
    }

    /**
     * Whether the value continues the line of the last two keyframes, so the last one can be moved instead of adding
     * another. A float or a double must be on the line, and the two keyframes must have the linear interpolation. An
     * integer or a long must go on at a step of exactly +1 or -1 per tick, and the line must give back every whole tick
     * of the run exactly (their factories cut the value they interpolate), and the run is at most
     * {@link LinearRun#MAX_COUNTER_RUN} ticks long. The value of the track of an NBT key counts as the number it
     * holds, when the three keyframes are present and of the same kind. Anything else is not a line that can be
     * stretched.
     */
    public boolean canExtendLine(float tick, T value)
    {
        int size = this.list.size();

        if (size < 2)
        {
            return false;
        }

        Keyframe<T> a = this.list.get(size - 2);
        Keyframe<T> b = this.list.get(size - 1);

        if (value instanceof NbtTrackValue wrapped)
        {
            if (!(a.getValue() instanceof NbtTrackValue first) || !(b.getValue() instanceof NbtTrackValue second) || !wrapped.sameNumberAs(first) || !wrapped.sameNumberAs(second))
            {
                return false;
            }

            return wrapped.isReal() ? this.canExtendRealLine(a, b, tick, wrapped.payload()) : this.canExtendCountLine(a, b, tick, wrapped.payload(), wrapped);
        }

        if (value instanceof Double || value instanceof Float)
        {
            return this.canExtendRealLine(a, b, tick, value);
        }

        if (value instanceof Integer || value instanceof Long)
        {
            return this.canExtendCountLine(a, b, tick, value, null);
        }

        return false;
    }

    private static Number numberOf(Object value)
    {
        Object payload = value instanceof NbtTrackValue wrapped ? wrapped.payload() : value;

        return payload instanceof Number number ? number : null;
    }

    private boolean canExtendRealLine(Keyframe<T> a, Keyframe<T> b, float tick, Object value)
    {
        Number first = numberOf(a.getValue());
        Number second = numberOf(b.getValue());

        if (first == null || second == null || !(value instanceof Double || value instanceof Float))
        {
            return false;
        }

        if (a.getInterpolation().getInterp() != Interpolations.LINEAR || b.getInterpolation().getInterp() != Interpolations.LINEAR)
        {
            return false;
        }

        return LinearRun.continues(a.getTick(), first.doubleValue(), b.getTick(), second.doubleValue(), tick, ((Number) value).doubleValue());
    }

    /** @param wrapped the value of the track of an NBT key that holds the number, or {@code null} when it is the number itself */
    private boolean canExtendCountLine(Keyframe<T> a, Keyframe<T> b, float tick, Object value, NbtTrackValue wrapped)
    {
        Number first = numberOf(a.getValue());
        Number second = numberOf(b.getValue());

        if (first == null || second == null || !(value instanceof Integer || value instanceof Long) || first.getClass() != value.getClass() || second.getClass() != value.getClass())
        {
            return false;
        }

        /* A step becomes the line when the run starts at it; any other interpolation is somebody's choice */
        IInterp interp = a.getInterpolation().getInterp();

        if (interp != Interpolations.LINEAR && interp != Interpolations.CONST)
        {
            return false;
        }

        int step = LinearRun.unitStep(a.getTick(), first.longValue(), b.getTick(), second.longValue(), tick, ((Number) value).longValue());

        if (step == 0 || tick - a.getTick() > LinearRun.MAX_COUNTER_RUN)
        {
            return false;
        }

        /* The proof: a line of the same two points, asked for every whole tick, must give the integers that were sampled */
        KeyframeChannel<T> probe = new KeyframeChannel<>("", this.factory);

        probe.insert(a.getTick(), a.getValue(), false);
        probe.insert(tick, wrapped == null ? (T) value : (T) wrapped, false);

        for (int at = (int) a.getTick(); at <= (int) tick; at++)
        {
            Number sampled = numberOf(probe.interpolate(at));

            if (sampled == null || sampled.longValue() != first.longValue() + step * (at - (long) a.getTick()))
            {
                return false;
            }
        }

        return true;
    }

    /** Moves the last keyframe to the tick and gives it the value; call it only when {@link #canExtendLine} says so. */
    public void extendLine(float tick, T value)
    {
        int size = this.list.size();
        Keyframe<T> last = this.list.get(size - 1);

        this.preNotify();

        if (value instanceof Integer || value instanceof Long || value instanceof NbtTrackValue wrapped && wrapped.isCount())
        {
            /* The start of the run is a line from here on; the keyframe at its end keeps its own interpolation */
            this.list.get(size - 2).getInterpolation().setInterp(Interpolations.LINEAR);
        }

        last.setTick(tick);
        last.setValue(value);
        this.postNotify();
    }

    public void insertSpace(int where, int ticks)
    {
        KeyframeSegment<T> segment = this.findSegment(where);

        if (segment == null || where > segment.b.getTick())
        {
            return;
        }

        if (where < segment.a.getTick())
        {
            this.moveX(ticks);
        }
        else
        {
            BaseValue.edit(this, (__) ->
            {
                T copy = this.factory.copy(segment.createInterpolated());
                List<Keyframe<T>> keyframes = this.getKeyframes();

                for (int i = keyframes.indexOf(segment.b); i < keyframes.size(); i++)
                {
                    Keyframe<T> kf = keyframes.get(i);

                    kf.setTick(kf.getTick() + ticks);
                }

                Keyframe<T> kfA = keyframes.get(this.insert(where, copy));
                Keyframe<T> kfB = keyframes.get(this.insert(where + ticks, this.factory.copy(copy)));

                kfA.getInterpolation().setInterp(Interpolations.CONST);
                kfB.getInterpolation().copy(segment.a.getInterpolation());
            });
        }
    }

    /** Whether this is a track of a property of a form (color, scale, pose...), which has a default interpolation of its own; the others are of the replay itself (position, rotation...). */
    public boolean isModel()
    {
        return this.getParent() instanceof FormProperties;
    }

    /** Whether this is a track of choices that hold unless a key is told otherwise (see {@link ModifierKeyframePaths#isHeldChoicePath}). */
    public boolean holdsChoices()
    {
        return this.factory == KeyframeFactories.FLOAT && this.getParent() instanceof ModifierKeyframeMaps
            && ModifierKeyframePaths.isHeldChoicePath(this.getId());
    }

    /** A new key of such a track holds when it is the first one, and else goes as the key next to it does. */
    private void holdChoice(Keyframe<T> added, Keyframe<T> neighbour)
    {
        if (!this.holdsChoices())
        {
            return;
        }

        if (neighbour == null)
        {
            added.getInterpolation().setInterp(Interpolations.CONST);
        }
        else
        {
            added.getInterpolation().copy(neighbour.getInterpolation());
        }
    }

    /**
     * Insert a keyframe at given tick with given value
     *
     * This method is useful as it's not creating keyframes every time you
     * need to add some value, but rather inserts in correct order or
     * overwrites existing keyframe.
     *
     * Also, it returns index at which it was inserted.
     */
    public int insert(float tick, T value)
    {
        return this.insert(tick, value, true);
    }

    /**
     * Same as {@link #insert(float, Object)} but optionally skips Value
     * notifications (for UI batching via cache/submit).
     */
    public int insert(float tick, T value, boolean notify)
    {
        value = this.sanitizeInsertedValue(tick, value);

        if (notify)
        {
            this.preNotify();
        }

        Keyframe<T> prev;

        if (!this.list.isEmpty())
        {
            prev = this.list.get(0);

            if (tick < prev.getTick())
            {
                Keyframe<T> first = new Keyframe<>("", this.factory, tick, value);

                this.holdChoice(first, prev);
                this.add(0, first);
                this.sort();

                if (notify)
                {
                    this.postNotify();
                }

                return 0;
            }
        }

        prev = null;
        int index = 0;

        for (Keyframe<T> frame : this.list)
        {
            if (frame.getTick() == tick)
            {
                frame.setValue(value);
                frame.keys.setAll();

                if (notify)
                {
                    this.postNotify();
                }

                return index;
            }

            if (prev != null && tick > prev.getTick() && tick < frame.getTick())
            {
                break;
            }

            index++;
            prev = frame;
        }

        Keyframe<T> added = new Keyframe<T>("", this.factory, tick, value);

        this.holdChoice(added, index > 0 ? this.list.get(index - 1) : null);
        this.add(index, added);
        this.sort();

        if (notify)
        {
            this.postNotify();
        }

        return index;
    }

    public void sort()
    {
        this.list.sort((a, b) -> Float.compare(a.getTick(), b.getTick()));

        this.sync();
    }

    public void simplify()
    {
        if (this.list.size() <= 2)
        {
            return;
        }

        this.preNotify();

        for (int i = 1; i < this.list.size() - 1; i++)
        {
            Keyframe<T> prev = this.list.get(i - 1);
            Keyframe<T> current = this.list.get(i);
            Keyframe<T> next = this.list.get(i + 1);

            if (this.isRepeated(current, prev) && this.isRepeated(current, next))
            {
                this.list.remove(i);

                i -= 1;
            }
        }

        int size = this.list.size();

        if (this.isRepeated(this.list.get(size - 1), this.list.get(size - 2)))
        {
            this.list.remove(size - 1);
        }

        this.sync();
        this.postNotify();
    }

    /** A keyframe that holds only some components is never taken for a repeated one: the rest of its value means nothing. */
    private boolean isRepeated(Keyframe<T> a, Keyframe<T> b)
    {
        return a.keys.isAll() && b.keys.isAll() && this.factory.compare(a.getValue(), b.getValue());
    }

    public void moveX(float offset)
    {
        this.preNotify();

        for (Keyframe<T> keyframe : this.list)
        {
            keyframe.setTick(keyframe.getTick() + offset);
        }

        this.postNotify();
    }

    @Override
    protected Keyframe<T> create(String id)
    {
        return new Keyframe<>(id, this.factory);
    }

    /**
     * Takes the factory of the property the channel belongs to, when the channel was saved with another one that turns into it:
     * a colour that used to be stored as an integer (the ARGB of the colour is the same number). The keys are rewritten through
     * their data, so their interpolation, handles and curves stay as they were.
     *
     * @return whether the channel changed
     */
    public boolean convert(IKeyframeFactory<?> target)
    {
        boolean color = this.factory == KeyframeFactories.INTEGER && target == KeyframeFactories.COLOR;
        /* The first tracks of the points of a path had no handles */
        boolean point = this.factory == KeyframeFactories.TRANSFORM && target == KeyframeFactories.PATH_POINT;

        if (!color && !point)
        {
            return false;
        }

        MapType data = this.toData().asMap();

        data.putString("type", CollectionUtils.getKey(KeyframeFactories.FACTORIES, target));
        this.fromData(data);

        return this.factory == target;
    }

    @Override
    public BaseType toData()
    {
        this.sanitizeRuntimeKeyframes();

        MapType data = new MapType();

        data.put("keyframes", super.toData());
        data.putString("type", CollectionUtils.getKey(KeyframeFactories.FACTORIES, this.factory));

        return data;
    }

    @Override
    public void fromData(BaseType data)
    {
        if (!data.isMap())
        {
            return;
        }

        MapType map = data.asMap();
        IKeyframeFactory<T> factory = KeyframeFactories.FACTORIES.get(map.getString("type"));

        if (factory != null)
        {
            this.factory = factory;
        }
        else if (this.factory != null)
        {
            /* A channel that loses its factory crashes the editor later, so it keeps the one it has */
            return;
        }

        super.fromData(map.getList("keyframes"));

        this.sort();
        this.sanitizeRuntimeKeyframes();
    }

    @SuppressWarnings("unchecked")
    private T sanitizeInsertedValue(float tick, T value)
    {
        if (!this.isTextureLinkChannel() || !(value instanceof Link link) || !TextureTweenBridge.isRuntimeLink(link))
        {
            return value;
        }

        Link before = null;
        Link after = null;

        for (Keyframe<T> keyframe : this.list)
        {
            if (!(keyframe.getValue() instanceof Link candidate) || TextureTweenBridge.isRuntimeLink(candidate))
            {
                continue;
            }

            if (keyframe.getTick() == tick)
            {
                return (T) candidate;
            }

            if (keyframe.getTick() < tick)
            {
                before = candidate;
            }
            else if (after == null)
            {
                after = candidate;
            }
        }

        return (T) TextureTweenBridge.recoverPersistentSource(link, before, after);
    }

    @SuppressWarnings("unchecked")
    private void sanitizeRuntimeKeyframes()
    {
        if (!this.isTextureLinkChannel() || this.list.isEmpty())
        {
            return;
        }

        for (int i = 0; i < this.list.size(); i++)
        {
            Keyframe<T> keyframe = this.list.get(i);

            if (!(keyframe.getValue() instanceof Link link) || !TextureTweenBridge.isRuntimeLink(link))
            {
                continue;
            }

            Link previous = this.findNeighborPersistentLink(i, -1);
            Link next = this.findNeighborPersistentLink(i, 1);

            keyframe.setValue((T) TextureTweenBridge.recoverPersistentSource(link, previous, next), false);
        }
    }

    private Link findNeighborPersistentLink(int startIndex, int step)
    {
        for (int index = startIndex + step; index >= 0 && index < this.list.size(); index += step)
        {
            T candidate = this.list.get(index).getValue();

            if (candidate instanceof Link link && !TextureTweenBridge.isRuntimeLink(link))
            {
                return link;
            }
        }

        return null;
    }

    private boolean isTextureLinkChannel()
    {
        return this.factory == KeyframeFactories.LINK && TextureTweenMode.isTextureChannel(this.getId());
    }

    public void copyKeyframes(KeyframeChannel<T> channel)
    {
        this.list.clear();

        for (Keyframe<T> keyframe : channel.getKeyframes())
        {
            Keyframe<T> value = new Keyframe<>(keyframe.getId(), keyframe.getFactory());

            value.copy(keyframe);
            this.add(value);
        }

        this.sort();
    }

    public void copyOver(KeyframeChannel channel, int tick)
    {
        if (this.factory != channel.factory || channel.isEmpty())
        {
            return;
        }

        this.preNotify();

        double start = tick + ((Keyframe) channel.getKeyframes().get(0)).getTick();

        this.list.removeIf((next) -> next.getTick() >= start);

        for (Object o : channel.getKeyframes())
        {
            Keyframe keyframe = (Keyframe) o;
            Keyframe value = new Keyframe<>(keyframe.getId(), keyframe.getFactory());

            value.fromData(keyframe.toData());
            value.setTick(tick + value.getTick());
            this.list.add(value);
        }

        this.sync();
        this.postNotify();
    }
}
