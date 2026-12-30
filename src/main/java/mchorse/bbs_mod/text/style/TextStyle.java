package mchorse.bbs_mod.text.style;

import java.util.HashMap;
import java.util.Map;

/** The look of a text at one moment: the properties that were given a value, and the initial value of the others. */
public final class TextStyle
{
    private final Map<TextStyleField<?>, Object> values = new HashMap<>();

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
