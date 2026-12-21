package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.variables.FilmVariablesLookup;
import mchorse.bbs_mod.film.variables.VariableReferences;
import mchorse.bbs_mod.modifiers.keyframes.ModifierColumnInvariant;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.keyframes.ModifierLinks;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeChannelSeeder;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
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
    public float getTick()
    {
        return (float) this.tickSupplier.getAsDouble();
    }

    @Override
    public ModifierKeyframeContext getKeyContext()
    {
        return this.context;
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
    public void writeFloatAt(String paramId, float tick, float value)
    {
        this.insertValue(paramId, value, tick);
    }

    @Override
    public List<float[]> selectedFloatKeys(String paramId)
    {
        List<float[]> keys = new ArrayList<>();

        if (this.keyframes == null || this.keyframes.getGraph() == null || paramId == null || paramId.isEmpty())
        {
            return keys;
        }

        String path = this.resolveWritePath(paramId);

        for (UIKeyframeSheet sheet : this.keyframes.getGraph().getSheets())
        {
            if (!sheet.id.equals(path))
            {
                continue;
            }

            for (Keyframe<?> key : sheet.selection.getSelected())
            {
                if (key.getValue() instanceof Number number)
                {
                    keys.add(new float[] {key.getTick(), number.floatValue()});
                }
                else if (key.getValue() instanceof Boolean flag)
                {
                    keys.add(new float[] {key.getTick(), flag ? 1F : 0F});
                }
            }
        }

        return keys;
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
            && !ModifierKeyframePaths.isFloatCompanionParam(paramId))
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

        /* A limb of a key is unticked at that key; the track is dropped only when no key has it ticked */
        if (paramId.startsWith("targets/") && this.untickTarget(paramId, path))
        {
            return;
        }

        channel = this.maps.get(path);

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
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void remapFloatChannels(List<String> targets, List<String> sources)
    {
        if (this.modifier == null || this.maps == null || targets == null || sources == null || targets.size() != sources.size())
        {
            return;
        }

        int count = targets.size();
        BaseType[] snapshot = new BaseType[count];
        KeyframeChannel[] destination = new KeyframeChannel[count];
        List<KeyframeChannel<?>> touched = new ArrayList<>();

        /* What every source holds now, before any track is written */
        for (int i = 0; i < count; i++)
        {
            KeyframeChannel source = sources.get(i) == null ? null : this.maps.get(this.resolveWritePath(sources.get(i)));

            snapshot[i] = source == null || source.isEmpty() ? null : source.toData();
        }

        boolean singleShot = !this.batching;
        boolean useCacheSubmit = this.keyframes != null;

        if (singleShot && useCacheSubmit)
        {
            this.keyframes.cacheKeyframes();
        }

        for (int i = 0; i < count; i++)
        {
            String path = this.resolveWritePath(targets.get(i));
            KeyframeChannel existing = this.maps.get(path);

            if (existing == null && snapshot[i] == null)
            {
                continue;
            }

            destination[i] = existing != null ? existing : this.maps.getOrCreate(path, KeyframeFactories.FLOAT);
            touched.add(destination[i]);
        }

        if (useCacheSubmit && !touched.isEmpty())
        {
            this.keyframes.ensureCachedChannels(touched);
        }

        for (int i = 0; i < count; i++)
        {
            if (destination[i] == null)
            {
                continue;
            }

            if (snapshot[i] == null)
            {
                destination[i].removeAll(!useCacheSubmit);
            }
            else
            {
                destination[i].fromData(snapshot[i]);
            }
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
    public boolean isHovered(String paramId)
    {
        if (this.keyframes == null || this.keyframes.getGraph() == null || this.keyframes.getContext() == null || paramId == null || paramId.isEmpty())
        {
            return false;
        }

        UIContext context = this.keyframes.getContext();

        if (!this.keyframes.area.isInside(context.mouseX, context.mouseY))
        {
            return false;
        }

        UIKeyframeSheet sheet = this.keyframes.getGraph().getSheet(context.mouseY);

        return sheet != null && sheet.id.equals(this.resolveWritePath(paramId));
    }

    @Override
    public boolean isSelected(String paramId)
    {
        if (this.keyframes == null || this.keyframes.getGraph() == null || paramId == null || paramId.isEmpty())
        {
            return false;
        }

        String path = this.resolveWritePath(paramId);

        /* Not just the first selected key: the key of a child track is selected together with its parent's of the same tick */
        for (UIKeyframeSheet sheet : this.keyframes.getGraph().getSheets())
        {
            if (sheet.id.equals(path) && sheet.selection.getFirst() != null)
            {
                return true;
            }
        }

        return false;
    }

    @Override
    public boolean hasKeys(String paramId)
    {
        if (this.modifier == null || this.maps == null || paramId == null || paramId.isEmpty())
        {
            return false;
        }

        String path = this.resolveWritePath(paramId);
        KeyframeChannel<?> channel = path == null ? null : this.maps.get(path);

        return (channel != null && !channel.isEmpty()) || (path != null && this.maps.hasExpression(path));
    }

    @Override
    public boolean supportsExpressions()
    {
        return this.modifier != null
            && this.maps != null
            && (this.context == ModifierKeyframeContext.FILM_REPLAY || this.context == ModifierKeyframeContext.FILM_CLIP
                || this.context == ModifierKeyframeContext.ANIMATION_STATE);
    }

    @Override
    public List<String> unknownVariables(String text)
    {
        if (!this.supportsExpressions())
        {
            return List.of();
        }

        FilmVariablesLookup lookup = this.maps.variablesAt(this.activeTick());

        return VariableReferences.unknown(text, lookup::has);
    }

    @Override
    public String readExpression(String paramId)
    {
        if (!this.supportsExpressions() || paramId == null || paramId.isEmpty())
        {
            return "";
        }

        return this.maps.getExpression(this.resolveWritePath(paramId));
    }

    @Override
    public void writeExpression(String paramId, String text)
    {
        if (!this.supportsExpressions() || paramId == null || paramId.isEmpty())
        {
            return;
        }

        String path = this.resolveWritePath(paramId);

        /* Nothing changes, nothing to commit (a number written over a parameter that has no expression) */
        if (this.maps.getExpression(path).equals(text == null ? "" : text.trim()))
        {
            return;
        }

        this.maps.setExpression(path, text);

        /* Inside a drag the commit waits for the end of the edit */
        if (!this.batching)
        {
            this.afterCommit.run();
        }
    }

    @Override
    public void writeBoolean(String paramId, boolean value)
    {
        this.insertValue(paramId, value);
    }

    @Override
    public void writeLink(String paramId, Link value)
    {
        this.insertValue(paramId, value);
    }

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void clearLink(String paramId)
    {
        if (this.modifier == null || this.maps == null || paramId == null || paramId.isEmpty())
        {
            return;
        }

        String path = this.resolveWritePath(paramId);
        KeyframeChannel channel = path.isEmpty() ? null : this.maps.get(path);

        if (channel == null || channel.isEmpty())
        {
            return;
        }

        float tick = this.activeTick();
        int index = -1;

        for (int i = 0; i < channel.getKeyframes().size(); i++)
        {
            if (Math.abs(((Keyframe) channel.getKeyframes().get(i)).getTick() - tick) < 0.001F)
            {
                index = i;
            }
        }

        /* Other keys remain, or there is no key at this tick: the image goes by a key of its own */
        if (index < 0 || channel.getKeyframes().size() > 1)
        {
            this.writeLink(paramId, ModifierLinks.NONE);

            return;
        }

        boolean singleShot = !this.batching;
        boolean useCacheSubmit = this.keyframes != null;

        if (singleShot && useCacheSubmit)
        {
            this.keyframes.cacheKeyframes();
        }

        if (useCacheSubmit)
        {
            this.keyframes.ensureCachedChannels(List.of(channel));
        }

        channel.remove(index, !useCacheSubmit);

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
    public void writeString(String paramId, String value)
    {
        this.insertValue(paramId, value);
    }

    @Override
    public String readString(String paramId, String stored)
    {
        if (this.modifier == null || this.maps == null || paramId == null || paramId.isEmpty())
        {
            return stored;
        }

        return ModifierKeyframeResolver.resolveString(this.context, this.maps, this.resolveWritePath(paramId), this.activeTick(), stored);
    }

    @Override
    public Link readLink(String paramId, Link stored)
    {
        if (this.modifier == null || this.maps == null || paramId == null || paramId.isEmpty())
        {
            return stored;
        }

        return ModifierKeyframeResolver.resolveLink(this.context, this.maps, this.resolveWritePath(paramId), this.activeTick(), stored);
    }

    @Override
    public int readChoice(String paramId, int formDefault)
    {
        if (this.modifier == null || this.maps == null || paramId == null || paramId.isEmpty())
        {
            return formDefault;
        }

        ModifierKeyframeResolver.ChoiceBlend blend = ModifierKeyframeResolver.resolveChoiceBlend(
            this.context,
            this.maps,
            this.resolveWritePath(paramId),
            this.activeTick(),
            formDefault
        );

        return blend.mix() < 0.5F ? blend.from() : blend.to();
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
        this.insertValue(paramId, value, null);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void insertValue(String paramId, Object value, Float atTick)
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
            || ModifierKeyframePaths.isFloatCompanionParam(paramId)))
        {
            this.keyframes.ensureCachedChannels(List.of(channel));
        }

        float tick = atTick != null ? atTick : singleShot ? (float) this.tickSupplier.getAsDouble() : this.activeTick();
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

        if (paramId.startsWith("targets/"))
        {
            this.pinTargetSiblings(channel, paramId.substring("targets/".length()), tick, !useCacheSubmit);
        }

        channel.insert(tick, value, !useCacheSubmit);
        ModifierColumnInvariant.afterParamWrite(
            this.maps,
            this.modifier,
            type,
            paramId,
            tick,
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

    /**
     * Before a limb is ticked at one key: every other key of the modifier gets the state the limb has there now, so the new track
     * does not hold the ticked state across all the keys (a track with one key is a constant). The ticked state belongs to that key.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private void pinTargetSiblings(KeyframeChannel channel, String limbPath, float tick, boolean notify)
    {
        String instanceId = this.modifier.instanceId.get();
        KeyframeChannel<?> parent = this.maps.get(ModifierKeyframePaths.path(instanceId, "enabled"));

        if (parent == null || parent.isEmpty())
        {
            return;
        }

        Set<String> formTargets = this.modifier.targetFilter.targets.get();
        List<Float> ticks = new ArrayList<>();

        for (Object key : parent.getKeyframes())
        {
            float at = ((Keyframe<?>) key).getTick();

            if (Math.abs(at - tick) > 1.0E-4F && !hasKeyAt(channel, at))
            {
                ticks.add(at);
            }
        }

        for (Float at : ticks)
        {
            float state = ModifierTargetWeights.resolve(this.context, this.maps, instanceId, limbPath, at, formTargets);

            channel.insert(at, state, notify);
        }
    }

    private static boolean hasKeyAt(KeyframeChannel<?> channel, float tick)
    {
        for (Keyframe<?> key : channel.getKeyframes())
        {
            if (Math.abs(key.getTick() - tick) <= 1.0E-4F)
            {
                return true;
            }
        }

        return false;
    }

    /** Unticks a limb at this key only: its track keeps the other keys, and goes away when no key has the limb ticked any more. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private boolean untickTarget(String paramId, String path)
    {
        this.insertValue(paramId, 0F);

        KeyframeChannel<Float> channel = (KeyframeChannel<Float>) this.maps.get(path);

        if (channel == null)
        {
            return true;
        }

        for (Keyframe<Float> key : channel.getKeyframes())
        {
            if (key.getValue() != null && key.getValue() >= ModifierTargetWeights.ON_THRESHOLD)
            {
                return true;
            }
        }

        return false;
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

        if (ModifierKeyframePaths.isFloatCompanionParam(paramId))
        {
            /* Relative per-target ids (<param>/limb|bindings/…) are already encoded after the bank. */
            return ModifierKeyframePaths.bankPrefix(instanceId) + paramId;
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

        /* mask/*, scope/*, targets/*, replay/*, and per-target tracks use float. */
        if (paramId.startsWith("mask/")
            || paramId.startsWith("scope/")
            || paramId.startsWith("targets/")
            || paramId.startsWith("replay/")
            || ModifierKeyframePaths.isFloatCompanionParam(paramId))
        {
            return this.maps.getOrCreate(path, KeyframeFactories.FLOAT);
        }

        return null;
    }

}
