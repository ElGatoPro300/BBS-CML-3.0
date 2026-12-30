package mchorse.bbs_mod.text.style;

import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The values that store the properties of a style in a group, each one with the ID of its property. */
public final class TextStyleValues
{
    private final Map<TextStyleField<?>, BaseKeyframeFactoryValue<?>> values = new LinkedHashMap<>();

    /** The letters that look different. */
    public final ValueTextSpans spans = new ValueTextSpans("text_spans");

    public TextStyleValues(List<TextStyleField<?>> fields)
    {
        for (TextStyleField<?> field : fields)
        {
            this.values.put(field, field.createValue(field.id));
        }
    }

    public Collection<TextStyleField<?>> getFields()
    {
        return Collections.unmodifiableSet(this.values.keySet());
    }

    public Collection<BaseKeyframeFactoryValue<?>> getValues()
    {
        return Collections.unmodifiableCollection(this.values.values());
    }

    @SuppressWarnings("unchecked")
    public <T> BaseKeyframeFactoryValue<T> get(TextStyleField<T> field)
    {
        return (BaseKeyframeFactoryValue<T>) this.values.get(field);
    }

    public TextStyle sample()
    {
        TextStyle style = new TextStyle();

        this.values.forEach((field, value) -> style.set(field, value.get()));
        style.setSpans(this.spans.get());

        return style;
    }
}
