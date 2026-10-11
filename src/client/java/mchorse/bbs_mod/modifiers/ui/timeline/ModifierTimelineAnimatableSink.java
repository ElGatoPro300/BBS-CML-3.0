package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.function.DoubleSupplier;

/**
 * Inserts/updates float channels on {@link ModifierKeyframeMaps} at a supplied
 * tick (selected keyframe of this modifier, else playhead); reads via
 * {@link ModifierKeyframeResolver} at the same tick.
 *
 * <p>Writes are batched through {@link UIKeyframes#cacheKeyframes()} /
 * {@link UIKeyframes#submitKeyframes()} so trackpad drags become one undo step.</p>
 */
public final class ModifierTimelineAnimatableSink implements ModifierAnimatableSink
{
    private final Modifier modifier;
    private final ModifierKeyframeMaps maps;
    private final ModifierKeyframeContext context;
    private final DoubleSupplier tickSupplier;
    private final UIKeyframes keyframes;
    private final Runnable afterCommit;

    private boolean batching;

    public ModifierTimelineAnimatableSink(
        Modifier modifier,
        ModifierKeyframeMaps maps,
        ModifierKeyframeContext context,
        DoubleSupplier tickSupplier,
        UIKeyframes keyframes,
        Runnable afterCommit
    )
    {
        this.modifier = modifier;
        this.maps = maps;
        this.context = context == null ? ModifierKeyframeContext.FILM_REPLAY : context;
        this.tickSupplier = tickSupplier == null ? () -> 0D : tickSupplier;
        this.keyframes = keyframes;
        this.afterCommit = afterCommit == null ? () ->
        {
        } : afterCommit;
    }

    @Override
    public void beginEdit()
    {
        if (this.batching)
        {
            return;
        }

        this.batching = true;

        if (this.keyframes != null)
        {
            this.keyframes.cacheKeyframes();
        }
    }

    @Override
    public void endEdit()
    {
        if (!this.batching)
        {
            return;
        }

        this.batching = false;

        if (this.keyframes != null)
        {
            this.keyframes.submitKeyframes();
        }

        this.afterCommit.run();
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
        boolean singleShot = !this.batching;
        boolean useCacheSubmit = this.keyframes != null;

        if (singleShot && useCacheSubmit)
        {
            this.keyframes.cacheKeyframes();
        }

        /* Quiet mutate when cache/submit owns undo; otherwise notify Value tree. */
        channel.insert((float) this.tickSupplier.getAsDouble(), value, !useCacheSubmit);

        if (useCacheSubmit)
        {
            this.keyframes.triggerChange();
        }

        if (singleShot)
        {
            if (useCacheSubmit)
            {
                this.keyframes.submitKeyframes();
            }

            this.afterCommit.run();
        }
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
