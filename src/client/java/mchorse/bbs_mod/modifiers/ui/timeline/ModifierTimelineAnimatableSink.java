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
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.function.DoubleSupplier;

/**
 * Inserts/updates float channels on {@link ModifierKeyframeMaps} at a supplied
 * tick (selected keyframe of this modifier, else playhead); reads via
 * {@link ModifierKeyframeResolver} at the same tick.
 *
 * <p>Supports instance {@link BaseKeyframeFactoryValue} params (amount/speed/
 * enabled/envelope) and path-only channels ({@code mask/*}, {@code scope/*},
 * {@code targets/*}).</p>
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
    public boolean isEditing()
    {
        return this.batching;
    }

    @Override
    public void writeFloat(String paramId, float value)
    {
        this.insertValue(paramId, value);
    }

    @Override
    public float readFloat(String paramId, float formDefault)
    {
        if (this.modifier == null || this.maps == null || paramId == null || paramId.isEmpty())
        {
            return formDefault;
        }

        return ModifierKeyframeResolver.resolveFloat(
            this.context,
            this.maps,
            this.resolveWritePath(paramId),
            (float) this.tickSupplier.getAsDouble(),
            formDefault
        );
    }

    @Override
    public void writeBoolean(String paramId, boolean value)
    {
        this.insertValue(paramId, value);
    }

    @Override
    public boolean readBoolean(String paramId, boolean formDefault)
    {
        if (this.modifier == null || this.maps == null || paramId == null || paramId.isEmpty())
        {
            return formDefault;
        }

        return ModifierKeyframeResolver.resolveBoolean(
            this.context,
            this.maps,
            this.resolveWritePath(paramId),
            (float) this.tickSupplier.getAsDouble(),
            formDefault
        );
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void insertValue(String paramId, Object value)
    {
        if (this.modifier == null || this.maps == null || paramId == null || paramId.isEmpty() || value == null)
        {
            return;
        }

        String path = this.resolveWritePath(paramId);

        if (path.isEmpty())
        {
            return;
        }

        KeyframeChannel channel = this.channelForWrite(paramId, path);

        if (channel == null)
        {
            return;
        }

        boolean singleShot = !this.batching;
        boolean useCacheSubmit = this.keyframes != null;

        if (singleShot && useCacheSubmit)
        {
            this.keyframes.cacheKeyframes();
        }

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

    private String resolveWritePath(String paramId)
    {
        String instanceId = this.modifier.instanceId.get();

        if (paramId.startsWith("mask/"))
        {
            return ModifierKeyframePaths.maskPath(instanceId, paramId.substring("mask/".length()));
        }

        if (paramId.startsWith("scope/"))
        {
            return ModifierKeyframePaths.scopePath(instanceId, paramId.substring("scope/".length()));
        }

        if (paramId.startsWith("targets/"))
        {
            return ModifierKeyframePaths.targetPath(instanceId, paramId.substring("targets/".length()));
        }

        return ModifierKeyframePaths.path(instanceId, paramId);
    }

    @SuppressWarnings("rawtypes")
    private KeyframeChannel channelForWrite(String paramId, String path)
    {
        BaseValue field = this.modifier.get(paramId);

        if (field instanceof BaseKeyframeFactoryValue<?> factoryValue)
        {
            return this.maps.getOrCreate(path, factoryValue.getFactory());
        }

        /* mask/*, scope/*, and targets/* use the shared float factory. */
        if (paramId.startsWith("mask/") || paramId.startsWith("scope/") || paramId.startsWith("targets/"))
        {
            return this.maps.getOrCreate(path, KeyframeFactories.FLOAT);
        }

        return null;
    }
}
