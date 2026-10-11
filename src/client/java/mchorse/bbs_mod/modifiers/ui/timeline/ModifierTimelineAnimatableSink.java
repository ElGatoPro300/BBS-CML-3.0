package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.function.DoubleSupplier;

/**
 * Inserts/updates float channels on {@link ModifierKeyframeMaps} at a supplied
 * tick (selected keyframe of this modifier, else playhead); reads via
 * {@link ModifierKeyframeResolver} at the same tick.
 */
public final class ModifierTimelineAnimatableSink implements ModifierAnimatableSink
{
    private final Modifier modifier;
    private final ModifierKeyframeMaps maps;
    private final ModifierKeyframeContext context;
    private final DoubleSupplier tickSupplier;
    private final Runnable afterWrite;

    public ModifierTimelineAnimatableSink(
        Modifier modifier,
        ModifierKeyframeMaps maps,
        ModifierKeyframeContext context,
        DoubleSupplier tickSupplier,
        Runnable afterWrite
    )
    {
        this.modifier = modifier;
        this.maps = maps;
        this.context = context == null ? ModifierKeyframeContext.FILM_REPLAY : context;
        this.tickSupplier = tickSupplier == null ? () -> 0D : tickSupplier;
        this.afterWrite = afterWrite == null ? () ->
        {
        } : afterWrite;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void writeFloat(String paramId, float value)
    {
        if (this.modifier == null || this.maps == null || paramId == null || paramId.isEmpty())
        {
            return;
        }

        BaseValue field = this.modifier.get(paramId);

        if (!(field instanceof BaseKeyframeFactoryValue<?> factoryValue))
        {
            return;
        }

        String path = ModifierKeyframePaths.path(this.modifier.instanceId.get(), paramId);

        if (path.isEmpty())
        {
            return;
        }

        KeyframeChannel<?> raw = this.maps.getOrCreate(path, factoryValue.getFactory());

        if (raw == null)
        {
            return;
        }

        KeyframeChannel<Float> channel = (KeyframeChannel<Float>) raw;

        channel.insert((float) this.tickSupplier.getAsDouble(), value);
        this.afterWrite.run();
    }

    @Override
    public float readFloat(String paramId, float formDefault)
    {
        if (this.modifier == null || this.maps == null || paramId == null || paramId.isEmpty())
        {
            return formDefault;
        }

        String path = ModifierKeyframePaths.path(this.modifier.instanceId.get(), paramId);

        return ModifierKeyframeResolver.resolveFloat(
            this.context,
            this.maps,
            path,
            (float) this.tickSupplier.getAsDouble(),
            formDefault
        );
    }
}
