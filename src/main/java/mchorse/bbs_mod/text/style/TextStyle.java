package mchorse.bbs_mod.text.style;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** The look of a text at one moment: the properties that were given a value, and the initial value of the others. */
public final class TextStyle
{
    private final Map<TextStyleField<?>, Object> values = new HashMap<>();
    private TextSpans spans = TextSpans.EMPTY;

    /** Reads the properties that the data has, each one with its ID. */
    public static TextStyle fromData(MapType data, Collection<TextStyleField<?>> fields)
    {
        TextStyle style = new TextStyle();

        for (TextStyleField<?> field : fields)
        {
            if (data.has(field.id))
            {
                BaseKeyframeFactoryValue<?> value = field.createValue(field.id);

                value.fromData(data.get(field.id));
                style.set(field, value.get());
            }
        }

        return style;
    }

    public MapType toData()
    {
        MapType data = new MapType();

        for (TextStyleField<?> field : this.values.keySet())
        {
            data.put(field.id, this.toData(field));
        }

        return data;
    }

    private <T> BaseType toData(TextStyleField<T> field)
    {
        BaseKeyframeFactoryValue<T> value = field.createValue(field.id);

        value.setDirect(this.get(field));

        return value.toData();
    }

    public TextStyle copy()
    {
        TextStyle style = new TextStyle();

        style.values.putAll(this.values);
        style.spans = this.spans;

        return style;
    }

    /** The properties that were given a value. */
    public Set<TextStyleField<?>> getFields()
    {
        return Collections.unmodifiableSet(this.values.keySet());
    }

    public boolean has(TextStyleField<?> field)
    {
        return this.values.containsKey(field);
    }

    /** The letters that look different. */
    public TextSpans getSpans()
    {
        return this.spans;
    }

    public void setSpans(TextSpans spans)
    {
        this.spans = spans;
    }

    public <T> TextStyle set(TextStyleField<T> field, Object value)
    {
        this.values.put(field, field.sanitize(value));

        return this;
    }

    @SuppressWarnings("unchecked")
    public <T> T get(TextStyleField<T> field)
    {
        return (T) this.values.getOrDefault(field, field.initial);
    }

    /** Whether nothing differs from a text without a style, which the renderers of the game can draw. */
    public boolean isPlain()
    {
        if (!this.spans.isEmpty())
        {
            return false;
        }

        for (Map.Entry<TextStyleField<?>, Object> entry : this.values.entrySet())
        {
            if (!entry.getKey().initial.equals(entry.getValue()))
            {
                return false;
            }
        }

        return true;
    }
}
