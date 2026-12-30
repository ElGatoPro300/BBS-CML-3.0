package mchorse.bbs_mod.text.style;

import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Color;

import java.util.List;

/**
 * One property of the look of a text. What stores it (a form, a subtitle, a saved style), its control in the editors and its track are all made
 * from this, so a new property is written once. The ID is what files keep.
 */
public final class TextStyleField<T>
{
    public final String id;
    public final String group;
    public final Kind kind;
    public final T initial;
    public final float min;
    public final float max;
    /** The names of the choices, in the order of their numbers. */
    public final List<String> options;

    public static TextStyleField<Float> number(String id, String group, float initial, float min, float max)
    {
        return new TextStyleField<>(id, group, Kind.NUMBER, initial, min, max, List.of());
    }

    public static TextStyleField<Color> color(String id, String group, int argb)
    {
        return new TextStyleField<>(id, group, Kind.COLOR, Color.rgba(argb), 0F, 0F, List.of());
    }

    public static TextStyleField<Boolean> flag(String id, String group)
    {
        return new TextStyleField<>(id, group, Kind.FLAG, false, 0F, 1F, List.of());
    }

    public static TextStyleField<Integer> option(String id, String group, String... options)
    {
        return new TextStyleField<>(id, group, Kind.OPTION, 0, 0F, options.length - 1, List.of(options));
    }

    private TextStyleField(String id, String group, Kind kind, T initial, float min, float max, List<String> options)
    {
        this.id = id;
        this.group = group;
        this.kind = kind;
        this.initial = initial;
        this.min = min;
        this.max = max;
        this.options = options;
    }

    /** Whether it jumps from a keyframe to the next one instead of blending. */
    public boolean isDiscrete()
    {
        return this.kind == Kind.FLAG || this.kind == Kind.OPTION;
    }

    @SuppressWarnings("unchecked")
    public BaseKeyframeFactoryValue<T> createValue(String id)
    {
        return (BaseKeyframeFactoryValue<T>) switch (this.kind)
        {
            case NUMBER -> new ValueFloat(id, (Float) this.initial, this.min, this.max);
            case COLOR -> new ValueColor(id, ((Color) this.initial).copy());
            case FLAG -> new ValueBoolean(id, (Boolean) this.initial);
            case OPTION -> new ValueInt(id, (Integer) this.initial, 0, this.options.size() - 1);
        };
    }

    /** The value within what the property takes, or its initial one when it is not of its kind. */
    @SuppressWarnings("unchecked")
    public T sanitize(Object value)
    {
        return (T) switch (this.kind)
        {
            case NUMBER -> value instanceof Number number && Float.isFinite(number.floatValue())
                ? (Object) Math.max(this.min, Math.min(this.max, number.floatValue())) : this.initial;
            case COLOR -> value instanceof Color color ? color : this.initial;
            case FLAG -> value instanceof Boolean ? value : this.initial;
            case OPTION -> value instanceof Number number ? (Object) Math.max(0, Math.min(this.options.size() - 1, number.intValue())) : this.initial;
        };
    }

    public enum Kind
    {
        NUMBER, COLOR, FLAG, OPTION
    }
}
