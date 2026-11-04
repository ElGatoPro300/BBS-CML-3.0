package mchorse.bbs_mod.film.variables;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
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
    /** The value from which a number is true. */
    public static final double BOOL_THRESHOLD = 0.5D;

    private static final String KEYFRAMES = "keyframes";
    private static final String INT_KEYFRAMES = "int_keyframes";
    private static final String BOOL_KEYFRAMES = "bool_keyframes";
    private static final String KIND = "kind";

    public final ValueString name = new ValueString("name", "");
    public final ValueString label = new ValueString("label", "");
    public final ValueInt color = new ValueInt("color", DEFAULT_COLOR).color();
    /** The name of the group the track is listed in; empty is the default group. Written only when not empty. */
    public final ValueString group = new ValueString("group", "");
    /** The kind of the track ({@link VariableKind#id}); written only for an int or bool track. */
    public final ValueString kind = new ValueString(KIND, VariableKind.FLOAT.id);
    /** The keys of a float track. */
    public final KeyframeChannel<Double> keyframes = new KeyframeChannel<>(KEYFRAMES, KeyframeFactories.DOUBLE);
    /** The keys of an int track. */
    public final KeyframeChannel<Integer> intKeyframes = new KeyframeChannel<>(INT_KEYFRAMES, KeyframeFactories.INTEGER);
    /** The keys of a bool track. */
    public final KeyframeChannel<Boolean> boolKeyframes = new KeyframeChannel<>(BOOL_KEYFRAMES, KeyframeFactories.BOOLEAN);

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
        this.add(this.boolKeyframes);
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

    /** The kind of the track: float unless it was created as an int or a bool track. */
    public VariableKind getKind()
    {
        VariableKind kind = VariableKind.of(this.kind.get());

        return kind == null ? VariableKind.FLOAT : kind;
    }

    public boolean isInt()
    {
        return this.getKind() == VariableKind.INT;
    }

    public boolean isBool()
    {
        return this.getKind() == VariableKind.BOOL;
    }

    /** The keys of the track, whatever its kind: the double channel of a float track, the integer channel of an int one, the boolean channel of a bool one. */
    public KeyframeChannel<?> getChannel()
    {
        return this.channelOf(this.getKind());
    }

    private KeyframeChannel<?> channelOf(VariableKind kind)
    {
        switch (kind)
        {
            case INT:
                return this.intKeyframes;
            case BOOL:
                return this.boolKeyframes;
            default:
                return this.keyframes;
        }
    }

    /** A key value of a channel as a number: a boolean is 1 or 0. */
    private static double numberOf(Object value)
    {
        if (value instanceof Boolean)
        {
            return (Boolean) value ? 1D : 0D;
        }

        return ((Number) value).doubleValue();
    }

    /** A number as the key value of a kind: a whole number, a boolean from 0.5 up, or the number itself. */
    private static Object valueOf(VariableKind kind, double value)
    {
        switch (kind)
        {
            case INT:
                return (int) Math.round(value);
            case BOOL:
                return value >= BOOL_THRESHOLD;
            default:
                return value;
        }
    }

    /**
     * Changes the kind of the track and moves its keys to the channel of the new kind, one for one, keeping the tick, the
     * interpolation, the handles and the rest of what a key carries. The values are adapted: a float becomes the nearest whole number
     * (an int is widened back unchanged), and a number becomes true from 0.5 up (a boolean becomes 1 or 0). When the kinds cannot convert (see {@link VariableKind#canConvert}) the track starts over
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
        KeyframeChannel to = this.channelOf(target);
        boolean keep = VariableKind.canConvert(current, target);

        this.preNotify();

        to.removeAll(false);

        if (keep)
        {
            for (Object object : from.getKeyframes())
            {
                Keyframe source = (Keyframe) object;
                int index = to.insert(source.getTick(), valueOf(target, numberOf(source.getValue())), false);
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
            to.insert(0F, valueOf(target, 0D), false);
        }

        from.removeAll(false);
        this.kind.set(target.id);

        this.postNotify();

        return true;
    }

    /**
     * The value of the track at a tick, as a double whatever its kind: {@code 0} when it has no keys, the first key's value before it,
     * the last key's after it and the interpolation of the keys around it between them. An int track gives a whole number and a bool track
     * 1 or 0.
     */
    public double sample(double tick)
    {
        Object value = this.getChannel().interpolate((float) tick);

        return value == null ? 0D : numberOf(value);
    }

    @Override
    protected boolean canPersist(BaseValue value)
    {
        /* Sparse: a float track writes what it wrote before the kinds existed; an int or bool track writes its kind and its own channel */
        if (value == this.group)
        {
            return !this.group.get().isEmpty() && super.canPersist(value);
        }

        if (value == this.kind)
        {
            return this.getKind() != VariableKind.FLOAT && super.canPersist(value);
        }

        if (value == this.keyframes || value == this.intKeyframes || value == this.boolKeyframes)
        {
            return value == this.getChannel() && super.canPersist(value);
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
                map.remove(BOOL_KEYFRAMES);
            }
            else
            {
                /* Only the channel of the track's kind is read, and only when its keys are of the kind's value type */
                String own = kind == VariableKind.INT ? INT_KEYFRAMES : kind == VariableKind.BOOL ? BOOL_KEYFRAMES : KEYFRAMES;
                IKeyframeFactory<?> factory = kind == VariableKind.INT ? KeyframeFactories.INTEGER : kind == VariableKind.BOOL ? KeyframeFactories.BOOLEAN : KeyframeFactories.DOUBLE;

                for (String id : new String[] {KEYFRAMES, INT_KEYFRAMES, BOOL_KEYFRAMES})
                {
                    if (!id.equals(own) || (map.has(id) && !isChannelOf(map.get(id), factory)))
                    {
                        map.remove(id);
                    }
                }

                if (kind == VariableKind.FLOAT)
                {
                    map.remove(KIND);
                }
            }

            this.keyframes.removeAll(false);
            this.intKeyframes.removeAll(false);
            this.boolKeyframes.removeAll(false);
            /* A track that is reloaded without a kind is a float track again. Silent: loading is what an undo or redo does, and a
             * notification there would be recorded as a new change and break the order of the undo history. */
            this.kind.fromData(new StringType(kind == null ? VariableKind.FLOAT.id : kind.id));

            data = map;
        }

        super.fromData(data);
    }
}
