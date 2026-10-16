package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.keyframes.ModifierColumnInvariant;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeChannelSeeder;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;
import java.util.function.DoubleSupplier;

/**
 * Inserts/updates float channels on {@link ModifierKeyframeMaps} at a supplied
 * tick (selected keyframe of this modifier, else playhead); reads via
 * {@link ModifierKeyframeResolver} at the same tick.
 *
 * <p>Supports instance {@link BaseKeyframeFactoryValue} params (amount/speed/
 * enabled/envelope) and path-only channels ({@code mask/*}, {@code scope/*},
 * {@code targets/*}, {@code replay/*}).</p>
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
    /** Frozen tick for the open batch so mid-click selection loss cannot move writes. */
    private Double writeTickPin;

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
    public ModifierKeyframeMaps getMaps()
    {
        return this.maps;
    }

    @Override
    public void beginEdit()
    {
        if (this.batching)
        {
            return;
        }

        this.batching = true;
        this.writeTickPin = this.tickSupplier.getAsDouble();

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
        this.writeTickPin = null;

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
    @SuppressWarnings("rawtypes")
    public void clearFloatChannel(String paramId)
    {
        if (this.modifier == null || this.maps == null || paramId == null || paramId.isEmpty())
        {
            return;
        }

        if (!paramId.startsWith("mask/")
            && !paramId.startsWith("scope/")
            && !paramId.startsWith("targets/")
            && !paramId.startsWith("replay/")
            && !paramId.startsWith("phase/"))
        {
            return;
        }

        String path = this.resolveWritePath(paramId);

        if (path.isEmpty())
        {
            return;
        }

        KeyframeChannel channel = this.maps.get(path);

        if (channel == null || channel.isEmpty())
        {
            return;
        }

        boolean singleShot = !this.batching;
        boolean useCacheSubmit = this.keyframes != null;

        if (singleShot && useCacheSubmit)
        {
            this.keyframes.cacheKeyframes();
        }

        /* Pin BEFORE snapshot even when no dope/package sheet is selected. */
        if (useCacheSubmit)
        {
            this.keyframes.ensureCachedChannels(List.of(channel));
        }

        channel.removeAll(!useCacheSubmit);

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

        return ModifierKeyframeResolver.resolveFloat(
            this.context,
            this.maps,
            this.resolveWritePath(paramId),
            this.activeTick(),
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
            this.activeTick(),
            formDefault
        );
    }

    private float activeTick()
    {
        if (this.writeTickPin != null)
        {
            return this.writeTickPin.floatValue();
        }

        return (float) this.tickSupplier.getAsDouble();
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

        /* Companion writes must share undo with BEFORE even without sheet selection. */
        if (useCacheSubmit && (paramId.startsWith("mask/")
            || paramId.startsWith("scope/")
            || paramId.startsWith("targets/")
            || paramId.startsWith("replay/")
            || paramId.startsWith("phase/")))
        {
            this.keyframes.ensureCachedChannels(List.of(channel));
        }

        float tick = singleShot ? (float) this.tickSupplier.getAsDouble() : this.activeTick();
        IModifierType type = ModifierRegistry.INSTANCE.get(this.modifier.getType());

        if (paramId.startsWith("scope/"))
        {
            ModifierScopeChannelSeeder.ensureSiblingTicksPinned(
                this.maps,
                this.modifier.instanceId.get(),
                this.modifier.targetFilter,
                type,
                tick
            );
        }

        channel.insert(tick, value, !useCacheSubmit);
        ModifierColumnInvariant.afterParamWrite(
            this.maps,
            this.modifier,
            type,
            paramId,
            tick,
            this.isTrackGroupCollapsed(),
            this.context
        );

        if (paramId.startsWith("scope/") && value instanceof Float scopeValue)
        {
            ModifierScopeChannelSeeder.ensureComplementaryKeyAtTick(
                this.maps,
                this.modifier.instanceId.get(),
                type,
                tick,
                paramId.substring("scope/".length()),
                scopeValue.floatValue()
            );
        }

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
        ModifierKeyframeBank bank = this.maps.getActiveBank(instanceId);

        if (paramId.startsWith("mask/"))
        {
            return ModifierKeyframePaths.maskPath(instanceId, bank, paramId.substring("mask/".length()));
        }

        if (paramId.startsWith("scope/"))
        {
            return ModifierKeyframePaths.scopePath(instanceId, bank, paramId.substring("scope/".length()));
        }

        if (paramId.startsWith("targets/"))
        {
            return ModifierKeyframePaths.targetPath(instanceId, bank, paramId.substring("targets/".length()));
        }

        if ("phase".equals(paramId))
        {
            return ModifierKeyframePaths.phasePath(instanceId, bank);
        }

        if (paramId.startsWith("phase/limb/"))
        {
            return ModifierKeyframePaths.phaseLimbPath(
                instanceId, bank, paramId.substring("phase/limb/".length())
            );
        }

        if (paramId.startsWith("phase/"))
        {
            /* Relative phase extras (limb/bindings) already encoded after bank. */
            return ModifierKeyframePaths.bankPrefix(instanceId, bank) + paramId;
        }

        return ModifierKeyframePaths.path(instanceId, bank, paramId);
    }

    @SuppressWarnings("rawtypes")
    private KeyframeChannel channelForWrite(String paramId, String path)
    {
        BaseValue field = this.modifier.get(paramId);

        if (field instanceof BaseKeyframeFactoryValue<?> factoryValue)
        {
            return this.maps.getOrCreate(path, factoryValue.getFactory());
        }

        /* mask/*, scope/*, targets/*, replay/*, and phase/* extras use float. */
        if (paramId.startsWith("mask/")
            || paramId.startsWith("scope/")
            || paramId.startsWith("targets/")
            || paramId.startsWith("replay/")
            || paramId.startsWith("phase/"))
        {
            return this.maps.getOrCreate(path, KeyframeFactories.FLOAT);
        }

        return null;
    }

    /** Folded package → compact column seed on amount (and siblings). */
    private boolean isTrackGroupCollapsed()
    {
        String instanceId = this.modifier.instanceId.get();

        if (instanceId == null || instanceId.isEmpty())
        {
            return true;
        }

        if (BBSSettings.editorLayoutSettings == null)
        {
            return true;
        }

        return BBSSettings.editorLayoutSettings.isModifierTrackFolded(
            ModifiersConstants.modifierTrackFoldKey(instanceId), true
        );
    }
}
