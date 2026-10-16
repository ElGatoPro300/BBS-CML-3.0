package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierTargetFilter;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;
import mchorse.bbs_mod.utils.keyframes.factories.IOverlayChannelProvider;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeOverlayChannels;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/**
 * Shared numeric channel overlay math for {@link ModifierScope#REPLAY} and
 * {@link ModifierScope#CLIP} (and future channel-overlay scopes). Never writes
 * keyframes — callers mutate runtime / provider values only.
 *
 * <p>{@link ModifierReplayOverlay} remains the Replay/Properties stack walker;
 * Clip playback (C4) should call these helpers with clip-resolved providers.</p>
 */
public final class ModifierChannelOverlay
{
    public static final float APPLY_EPSILON = 1.0E-5F;
    public static final float BOOL_THRESHOLD = KeyframeOverlayChannels.BOOL_THRESHOLD;

    private ModifierChannelOverlay()
    {
    }

    /**
     * Scope multiplier for Shake channel-overlay strength.
     * <ul>
     *   <li>{@link ModifierScope#REPLAY} — {@code scope/replay} weight</li>
     *   <li>{@link ModifierScope#CLIP} — {@code 1} until a dedicated {@code scope/clip}
     *       channel exists (C1); binding weights still apply</li>
     *   <li>Other — {@code 0} (Form/Limb use MTI, not this path)</li>
     * </ul>
     */
    public static float resolveScopeStrengthMul(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
        float tick,
        ModifierTargetFilter filter
    )
    {
        if (filter == null)
        {
            return 0F;
        }

        ModifierScope scope = filter.getScope();

        if (scope == ModifierScope.REPLAY)
        {
            return ModifierScopeWeights.resolveReplay(context, maps, instanceId, bank, tick, filter);
        }

        if (scope == ModifierScope.CLIP)
        {
            return 1F;
        }

        return 0F;
    }

    /**
     * Expand binding channel selection to concrete overlay channel ids.
     */
    public static List<String> resolveApplyChannelIds(
        IOverlayChannelProvider provider,
        Object runtime,
        Set<String> selected
    )
    {
        List<String> applyIds = new ArrayList<>();

        if (provider == null || selected == null || selected.isEmpty())
        {
            return applyIds;
        }

        if (selected.contains(KeyframeOverlayChannels.SCALAR))
        {
            List<String> listed = provider.listOverlayChannels(runtime);

            if (listed == null || listed.isEmpty() || listed.equals(KeyframeOverlayChannels.SCALAR_IDS))
            {
                applyIds.add(KeyframeOverlayChannels.SCALAR);
            }
            else
            {
                applyIds.addAll(listed);
            }
        }
        else
        {
            applyIds.addAll(selected);
        }

        return applyIds;
    }

    /**
     * {@code scalarWave × strength × weight}, or {@code 0} when negligible.
     */
    public static float scaledDelta(float scalarWave, float strength, float weight)
    {
        if (weight <= APPLY_EPSILON || strength <= APPLY_EPSILON)
        {
            return 0F;
        }

        float delta = scalarWave * strength * weight;

        return Math.abs(delta) <= APPLY_EPSILON ? 0F : delta;
    }

    /**
     * Additive write on one overlay channel. Returns the new runtime object
     * (or {@code runtime} when unchanged / rejected).
     */
    @SuppressWarnings("rawtypes")
    public static Object applyChannelDelta(
        IOverlayChannelProvider provider,
        Object runtime,
        String channelId,
        float delta
    )
    {
        if (provider == null || runtime == null || channelId == null || channelId.isEmpty())
        {
            return runtime;
        }

        if (Math.abs(delta) <= APPLY_EPSILON)
        {
            return runtime;
        }

        float base = provider.readOverlayChannel(runtime, channelId);
        Object next = provider.writeOverlayChannel(runtime, channelId, base + delta);

        if (next == null || Objects.equals(runtime, next))
        {
            return runtime;
        }

        return next;
    }

    /**
     * Apply Shake contribution to every selected channel on {@code runtime}.
     *
     * <p>{@code weightForApplyId} receives each expanded apply channel id. When the
     * selection includes {@link KeyframeOverlayChannels#SCALAR}, callers typically
     * resolve weight from the {@code *} path for every expanded id (Replay parity).
     *
     * @return updated runtime (may be same instance if nothing changed)
     */
    @SuppressWarnings("rawtypes")
    public static Object applyShakeChannels(
        IOverlayChannelProvider provider,
        Object runtime,
        Set<String> selectedChannels,
        ModifierReplayShakeSample sample,
        ToDoubleFunction<String> weightForApplyId
    )
    {
        if (provider == null || runtime == null || sample == null
            || selectedChannels == null || weightForApplyId == null)
        {
            return runtime;
        }

        List<String> applyIds = resolveApplyChannelIds(provider, runtime, selectedChannels);

        if (applyIds.isEmpty())
        {
            return runtime;
        }

        Object current = runtime;

        for (String channelId : applyIds)
        {
            if (channelId == null || channelId.isEmpty())
            {
                continue;
            }

            float weight = (float) weightForApplyId.applyAsDouble(channelId);
            float delta = scaledDelta(sample.scalarWave(), sample.strength, weight);

            current = applyChannelDelta(provider, current, channelId, delta);
        }

        return current;
    }

    /**
     * Resolve enabled / envelope / amount / scope mul / wave sample for a Shake
     * instance under a channel-overlay scope. Shared by Replay and Clip walkers.
     *
     * @return {@code null} when disabled or strength ~0
     */
    public static ModifierReplayShakeSample resolveShakeSample(
        ShakeModifier shake,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        int stackIndex
    )
    {
        if (shake == null)
        {
            return null;
        }

        String instanceId = shake.instanceId.get();
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);
        boolean enabled = ModifierKeyframeResolver.resolveBoolean(
            context,
            maps,
            ModifierKeyframePaths.path(instanceId, bank, "enabled"),
            tick,
            shake.enabled.get()
        );

        if (!enabled)
        {
            return null;
        }

        float envelope = ModifierKeyframeResolver.resolveFloat(
            context,
            maps,
            ModifierKeyframePaths.path(instanceId, bank, "envelope"),
            tick,
            shake.envelope.get()
        );

        if (envelope <= 0F)
        {
            return null;
        }

        if (envelope > 1F)
        {
            envelope = 1F;
        }

        float amount = ModifierKeyframeResolver.resolveFloat(
            context,
            maps,
            ModifierKeyframePaths.path(instanceId, bank, "amount"),
            tick,
            shake.amount.get()
        );
        float scopeMul = resolveScopeStrengthMul(
            context, maps, instanceId, bank, tick, shake.targetFilter
        );
        float strength = amount * envelope * scopeMul;

        if (strength <= APPLY_EPSILON)
        {
            return null;
        }

        float speed = ModifierKeyframeResolver.resolveFloat(
            context,
            maps,
            ModifierKeyframePaths.path(instanceId, bank, "speed"),
            tick,
            shake.speed.get()
        );
        float phaseGeneral = ModifierKeyframeResolver.resolveFloat(
            context,
            maps,
            ModifierKeyframePaths.phasePath(instanceId, bank),
            tick,
            shake.phase.get()
        );
        float stackPhase = stackIndex < 0 ? 0F : stackIndex * 2.3999632F;
        float angleBase = tick * speed + stackPhase + phaseGeneral;

        return ModifierReplayShakeSample.atAngle(angleBase, strength, angleBase);
    }
}
