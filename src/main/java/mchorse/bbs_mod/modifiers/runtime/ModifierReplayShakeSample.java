package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;

/**
 * Procedural Shake sample + Replay-scope strength
 * ({@code amount × envelope × scope/replay}). Domain-pure; no Form/Limb MTI
 * (those scopes stay on {@link ModifierPosePlayback}).
 *
 * <p>{@link #angleBase} is {@code tick×speed + stackPhase + phaseGeneral}. Binding /
 * bone extras use {@link #withPhaseExtra(float)} (re-sample when ≠ 0).
 */
public final class ModifierReplayShakeSample
{
    public final float dx;
    public final float dy;
    public final float dz;
    /** {@code amount × envelope × scope/replay} (≥ 0). */
    public final float strength;
    /** Angle without binding/bone phase extras. */
    public final float angleBase;

    private ModifierReplayShakeSample(float dx, float dy, float dz, float strength, float angleBase)
    {
        this.dx = dx;
        this.dy = dy;
        this.dz = dz;
        this.strength = strength;
        this.angleBase = angleBase;
    }

    /**
     * 1D wave for numeric Replay channels (bodyYaw, floats, …).
     *
     * <p>Form/Limb apply {@code dx/dy/dz} on <em>separate</em> axes. Summing all
     * three into one channel mixes in {@code dz = sin(angle/2)}, which has half
     * the frequency and makes every other cycle a different amplitude. Using
     * {@code 2·dy = cos(angle)} keeps tick-0 non-zero (Form translate Y parity)
     * with a stable period matching {@code dx}/{@code dy}.
     */
    public float scalarWave()
    {
        return this.dy * 2F;
    }

    /**
     * Re-sample at {@code angleBase + phaseExtra}. Returns {@code this} when
     * {@code phaseExtra == 0} (shared unit sample).
     */
    public ModifierReplayShakeSample withPhaseExtra(float phaseExtra)
    {
        if (phaseExtra == 0F)
        {
            return this;
        }

        return atAngle(this.angleBase + phaseExtra, this.strength, this.angleBase);
    }

    /**
     * @return {@code null} when disabled / envelope zero / strength ~0
     */
    public static ModifierReplayShakeSample resolve(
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
        float scopeReplay = ModifierScopeWeights.resolveReplay(
            context, maps, instanceId, bank, tick, shake.targetFilter
        );
        float strength = amount * envelope * scopeReplay;

        if (strength <= ModifierReplayOverlay.APPLY_EPSILON)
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

        return atAngle(angleBase, strength, angleBase);
    }

    private static ModifierReplayShakeSample atAngle(float angle, float strength, float angleBase)
    {
        float dx = (float) Math.sin(angle);
        float dy = (float) (Math.cos(angle) * 0.5F);
        float dz = (float) (Math.sin(angle * 0.5F) * 0.5F);

        return new ModifierReplayShakeSample(dx, dy, dz, strength, angleBase);
    }
}
