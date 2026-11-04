package mchorse.bbs_mod.film.variables;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.Random;

/**
 * One track of the variables timeline: the stable name formulas read it by
 * ({@code bbs.local.<name>} or {@code bbs.global.<name>}, depending on the store that
 * owns it), an optional display label, the colour of the track, its value
 * {@link VariableKind kind} and its keyframes.
 *
 * <p>A float track keeps its keys in a double channel, as the curves of the Curve clip; an
 * int track keeps them in an integer channel. A track has both channels but only the one of
 * its kind is used and saved, so a track saved before the kinds existed (no {@code kind}
 * key) is a float track and saves exactly as it did. The kind is chosen when the track is
 * created and does not change. Zero-UI.</p>
 */
public class VariableTrack extends ValueGroup
{
    public static final int DEFAULT_COLOR = 0x7CCAC7;

    private static final String KEYFRAMES = "keyframes";
    private static final String INT_KEYFRAMES = "int_keyframes";
    private static final String KIND = "kind";

    public final ValueString name = new ValueString("name", "");
    public final ValueString label = new ValueString("label", "");
    public final ValueInt color = new ValueInt("color", DEFAULT_COLOR).color();
    /** The name of the group the track is listed in; empty is the default group. Written only when not empty. */
    public final ValueString group = new ValueString("group", "");
    /** The kind of the track ({@link VariableKind#id}); written only for an int track. */
    public final ValueString kind = new ValueString(KIND, VariableKind.FLOAT.id);
    /** The keys of a float track. */
    public final KeyframeChannel<Double> keyframes = new KeyframeChannel<>(KEYFRAMES, KeyframeFactories.DOUBLE);
    /** The keys of an int track. */
    public final KeyframeChannel<Integer> intKeyframes = new KeyframeChannel<>(INT_KEYFRAMES, KeyframeFactories.INTEGER);

    /**
     * A random RGB colour for a new track: any hue, saturated and bright enough
     * to read on the dark timeline.
     */
    public static int randomColor(Random random)
    {
        float hue = random.nextFloat();
        float saturation = 0.5F + random.nextFloat() * 0.25F;
        float value = 0.85F + random.nextFloat() * 0.1F;

        return Colors.HSVtoRGB(hue, saturation, value).getRGBColor() & Colors.RGB;
    }

    private static boolean isChannelOf(BaseType channel, IKeyframeFactory<?> factory)
    {
        return channel.isMap() && KeyframeFactories.FACTORIES.get(channel.asMap().getString("type")) == factory;
    }

    public VariableTrack(String id)
    {
        super(id);

        this.add(this.name);
        this.add(this.label);
        this.add(this.color);
        this.add(this.group);
        this.add(this.kind);
        this.add(this.keyframes);
        this.add(this.intKeyframes);
    }

    public String getName()
    {
        return this.name.get();
    }

    /** The label when it has one, otherwise the name. */
    public String getDisplayLabel()
    {
        String label = this.label.get().trim();

        return label.isEmpty() ? this.getName() : label;
    }

    /** The kind of the track: float unless it was created as an int track. */
    public VariableKind getKind()
    {
        return VariableKind.INT.id.equals(this.kind.get()) ? VariableKind.INT : VariableKind.FLOAT;
    }

    public boolean isInt()
    {
        return this.getKind() == VariableKind.INT;
    }

    /** The keys of the track, whatever its kind: the double channel of a float track, the integer channel of an int one. */
    public KeyframeChannel<? extends Number> getChannel()
    {
        return this.isInt() ? this.intKeyframes : this.keyframes;
    }

    /**
     * Changes the kind of the track and moves its keys to the channel of the new kind, one for one, keeping the tick, the
     * interpolation, the handles and the rest of what a key carries. The values are adapted: a float becomes the nearest whole number
     * (an int is widened back unchanged). When the kinds cannot convert (see {@link VariableKind#canConvert}) the track starts over
     * with one key {@code 0} at tick 0. One undo step.
     *
     * @return whether the kind changed
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public boolean convertTo(VariableKind target)
    {
        VariableKind current = this.getKind();

        if (target == null || target == current)
        {
            return false;
        }

        KeyframeChannel from = this.getChannel();
        KeyframeChannel to = target == VariableKind.INT ? this.intKeyframes : this.keyframes;
        boolean keep = VariableKind.canConvert(current, target);

        this.preNotify();

        to.removeAll(false);

        if (keep)
        {
            for (Object object : from.getKeyframes())
            {
                Keyframe source = (Keyframe) object;
                double value = ((Number) source.getValue()).doubleValue();
                int index = to.insert(source.getTick(), target == VariableKind.INT ? (Object) (int) Math.round(value) : (Object) value, false);
                Keyframe key = to.get(index);

                key.setDuration(source.getDuration());
                key.getInterpolation().copy(source.getInterpolation());
                key.curves.copy(source.curves);
                key.lx = source.lx;
                key.ly = source.ly;
                key.rx = source.rx;
                key.ry = source.ry;
            }
        }
        else
        {
            to.insert(0F, target == VariableKind.INT ? (Object) 0 : (Object) 0D, false);
        }

        from.removeAll(false);
        this.kind.set(target.id);

        this.postNotify();

        return true;
    }

    /**
     * The value of the track at a tick, as a double whatever its kind: {@code 0} when it has no keys, the first key's value before it,
     * the last key's after it and the interpolation of the keys around it between them. An int track gives a whole number.
     */
    public double sample(double tick)
    {
        Number value = this.getChannel().interpolate((float) tick);

        return value == null ? 0D : value.doubleValue();
    }

    @Override
    protected boolean canPersist(BaseValue value)
    {
        /* Sparse: a float track writes what it wrote before the kinds existed; an int track writes its kind and its own channel */
        if (value == this.group)
        {
            return !this.group.get().isEmpty() && super.canPersist(value);
        }

        if (value == this.kind || value == this.intKeyframes)
        {
            return this.isInt() && super.canPersist(value);
        }

        if (value == this.keyframes)
        {
            return !this.isInt() && super.canPersist(value);
        }

        return super.canPersist(value);
    }

    @Override
    public void fromData(BaseType data)
    {
        if (data.isMap())
        {
            MapType map = (MapType) data.asMap().copy();
            VariableKind kind = map.has(KIND) ? VariableKind.of(map.getString(KIND)) : VariableKind.FLOAT;

            if (kind == null)
            {
                /* A kind of a later version: an empty float track, nothing of its keys is read */
                map.remove(KIND);
                map.remove(KEYFRAMES);
                map.remove(INT_KEYFRAMES);
            }
            else if (kind == VariableKind.INT)
            {
                map.remove(KEYFRAMES);

                if (map.has(INT_KEYFRAMES) && !isChannelOf(map.get(INT_KEYFRAMES), KeyframeFactories.INTEGER))
                {
                    map.remove(INT_KEYFRAMES);
                }
            }
            else
            {
                map.remove(KIND);
                map.remove(INT_KEYFRAMES);

                /* Only keys of the track's own value type are read: keys of another (or an unknown) one are not */
                if (map.has(KEYFRAMES) && !isChannelOf(map.get(KEYFRAMES), KeyframeFactories.DOUBLE))
                {
                    map.remove(KEYFRAMES);
                }
            }

            this.keyframes.removeAll(false);
            this.intKeyframes.removeAll(false);
            /* A track that is reloaded without a kind is a float track again */
            this.kind.set(kind == VariableKind.INT ? VariableKind.INT.id : VariableKind.FLOAT.id);

            data = map;
        }

        super.fromData(data);
    }
}
