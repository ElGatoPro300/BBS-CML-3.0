package mchorse.bbs_mod.camera.clips.hud;

import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;

/** Deterministic, engine-independent authored boss bar content. */
public final class BossBarContent extends HudContent
{
    public final HudProperty<String> text = new HudProperty<>("text", new ValueString("value", ""), KeyframeFactories.STRING, true);
    public final HudProperty<Double> progress = new HudProperty<>("progress", new ValueDouble("value", 1D, 0D, 1D), KeyframeFactories.DOUBLE, false);
    public final HudProperty<Double> palette = new HudProperty<>("palette", new ValueDouble("value", 0D, 0D, 6D), KeyframeFactories.DOUBLE, true);
    public final HudProperty<Double> style = new HudProperty<>("style", new ValueDouble("value", 0D, 0D, 4D), KeyframeFactories.DOUBLE, true);
    public final HudProperty<Color> tint = new HudProperty<>("tint", new ValueColor("value", Color.rgba(0xFFFFFFFF)), KeyframeFactories.COLOR, false);
    public final HudProperty<Color> textColor = new HudProperty<>("text_color", new ValueColor("value", Color.rgba(0xFFFFFFFF)), KeyframeFactories.COLOR, false);
    public final HudProperty<Double> textSize = new HudProperty<>("text_size", new ValueDouble("value", 1D, 0.25D, 4D), KeyframeFactories.DOUBLE, false);
    public final HudProperty<Boolean> shadow = new HudProperty<>("shadow", new ValueBoolean("value", true), KeyframeFactories.BOOLEAN, true);

    public record State(String text, float progress, int palette, int style, int tint, int textColor, float textSize, boolean shadow)
    {}

    public BossBarContent(String id)
    {
        super(id);
        for (HudProperty<?> property : this.properties())
        {
            this.add(property);
        }
    }

    @Override
    public List<HudProperty<?>> properties()
    {
        return List.of(this.text, this.progress, this.palette, this.style, this.tint, this.textColor, this.textSize, this.shadow);
    }

    public State sample(float tick, boolean animated)
    {
        return this.sample(tick, animated, null, null);
    }

    public State sample(float tick, boolean animated, Clip clip, ClipContext<?, ?> context)
    {
        return new State(
            this.text.sample(tick, animated, clip, context),
            (float) clamp(this.progress.sample(tick, animated, clip, context), 0D, 1D),
            (int) clamp(this.palette.sample(tick, animated, clip, context), 0D, 6D),
            (int) clamp(this.style.sample(tick, animated, clip, context), 0D, 4D),
            this.tint.sample(tick, animated, clip, context).getARGBColor(),
            this.textColor.sample(tick, animated, clip, context).getARGBColor(),
            (float) clamp(this.textSize.sample(tick, animated, clip, context), 0.25D, 4D),
            this.shadow.sample(tick, animated, clip, context)
        );
    }

    private static double clamp(double value, double minimum, double maximum)
    {
        return Double.isFinite(value) ? Math.max(minimum, Math.min(maximum, value)) : minimum;
    }
}
