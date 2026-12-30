package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.camera.clips.hud.HudContent;
import mchorse.bbs_mod.camera.clips.hud.HudProperty;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.text.style.TextStyle;
import mchorse.bbs_mod.text.style.TextStyleField;
import mchorse.bbs_mod.text.style.TextStyleFields;
import mchorse.bbs_mod.text.style.ValueTextSpans;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Authored subtitle content, independent of placement and client font measurement. */
public final class SubtitleContent extends HudContent
{
    public final HudProperty<String> text = new HudProperty<>("text", new ValueString("value", ""), KeyframeFactories.STRING, true);
    public final HudProperty<String> font = new HudProperty<>("font", new ValueString("value", ""), KeyframeFactories.STRING, true);
    public final HudProperty<Double> size = number("size", 2D, 0.1D, 100D);
    public final HudProperty<Color> color = new HudProperty<>("color", new ValueColor("value", Color.rgba(0xFFFFFFFF)), KeyframeFactories.COLOR, false);
    public final HudProperty<Boolean> textShadow = flag("text_shadow", true);
    public final HudProperty<Color> background = new HudProperty<>("background", new ValueColor("value", Color.rgba(0)), KeyframeFactories.COLOR, false);
    public final HudProperty<Double> padding = number("padding", 2D, 0D, 100D);
    public final HudProperty<Double> lineHeight = number("line_height", 12D, 1D, 200D);
    public final HudProperty<Double> maxWidth = number("max_width", 220D, 0D, 2000D);
    public final HudProperty<Double> alignment = number("alignment", 0.5D, 0D, 1D);
    public final HudProperty<Double> shadow = number("shadow", 0D, 0D, 32D);
    public final HudProperty<Boolean> opaque = flag("opaque", false);
    public final HudProperty<Boolean> imageRight = flag("image_right", true);
    public final HudProperty<Double> imageScale = number("image_scale", 1D, 0D, 100D);

    /** The style of the text, each property with the ID of its field. */
    public final Map<TextStyleField<?>, HudProperty<?>> style = new LinkedHashMap<>();
    /** The letters that look different, at any moment of the clip. */
    public final ValueTextSpans spans = new ValueTextSpans("spans");
    private final List<HudProperty<?>> properties;

    public SubtitleContent(String id)
    {
        super(id);

        for (TextStyleField<?> field : TextStyleFields.SUBTITLE)
        {
            this.style.put(field, styled(field));
        }

        List<HudProperty<?>> properties = new ArrayList<>(List.of(this.text, this.font, this.size, this.color, this.textShadow, this.background, this.padding,
            this.lineHeight, this.maxWidth, this.alignment, this.shadow, this.opaque, this.imageRight, this.imageScale));

        properties.addAll(this.style.values());
        this.properties = Collections.unmodifiableList(properties);

        for (HudProperty<?> property : this.properties())
        {
            this.add(property);
        }

        this.add(this.spans);
    }

    private static HudProperty<Double> number(String id, double value, double min, double max)
    {
        return new HudProperty<>(id, new ValueDouble("value", value, min, max), KeyframeFactories.DOUBLE, false);
    }

    private static <T> HudProperty<T> styled(TextStyleField<T> field)
    {
        BaseKeyframeFactoryValue<T> value = field.createValue("value");

        return new HudProperty<>(field.id, value, value.getFactory(), field.isDiscrete());
    }

    @SuppressWarnings("unchecked")
    public <T> HudProperty<T> getStyle(TextStyleField<T> field)
    {
        return (HudProperty<T>) this.style.get(field);
    }

    private static HudProperty<Boolean> flag(String id, boolean value)
    {
        return new HudProperty<>(id, new ValueBoolean("value", value), KeyframeFactories.BOOLEAN, true);
    }

    @Override
    public List<HudProperty<?>> properties()
    {
        return this.properties;
    }

    public void sample(Subtitle target, float tick, boolean animated)
    {
        this.sample(target, tick, animated, null, null);
    }

    public void sample(
        Subtitle target,
        float tick,
        boolean animated,
        Clip clip,
        ClipContext<?, ?> context
    )
    {
        target.label = this.text.sample(tick, animated, clip, context);
        target.font = this.font.sample(tick, animated, clip, context);
        target.size = (float) bounded(this.size.sample(tick, animated, clip, context), 0.1D, 100D);
        target.color = this.color.sample(tick, animated, clip, context).getARGBColor();
        target.textShadow = this.textShadow.sample(tick, animated, clip, context);
        target.backgroundColor = this.background.sample(tick, animated, clip, context).getARGBColor();
        target.backgroundOffset = (float) bounded(this.padding.sample(tick, animated, clip, context), 0D, 100D);
        target.lineHeight = (int) bounded(this.lineHeight.sample(tick, animated, clip, context), 1D, 200D);
        target.maxWidth = (int) bounded(this.maxWidth.sample(tick, animated, clip, context), 0D, 2000D);
        target.alignment = (float) bounded(this.alignment.sample(tick, animated, clip, context), 0D, 1D);
        target.shadow = (float) bounded(this.shadow.sample(tick, animated, clip, context), 0D, 32D);
        target.shadowOpaque = this.opaque.sample(tick, animated, clip, context);
        target.imageRight = this.imageRight.sample(tick, animated, clip, context);
        target.style = new TextStyle();
        target.style.setSpans(this.spans.get());
        this.style.forEach((field, property) -> target.style.set(field, property.sample(tick, animated, clip, context)));
        target.imageScale = (float) bounded(this.imageScale.sample(tick, animated, clip, context), 0D, 100D);
    }

    private static double bounded(double value, double min, double max)
    {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : min;
    }
}
