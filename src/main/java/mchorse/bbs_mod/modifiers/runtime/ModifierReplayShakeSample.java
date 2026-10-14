package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;

/**
 * Procedural Shake sample + Replay-scope strength ({@code amount × envelope}).
 * Domain-pure; no Form/Limb MTI (those scopes stay on {@link ModifierPosePlayback}).
 */
public final class ModifierReplayShakeSample
{
    public final float dx;
    public final float dy;
    public final float dz;
    /** {@code amount × envelope} (≥ 0). */
    public final float strength;

    private ModifierReplayShakeSample(float dx, float dy, float dz, float strength)
    {
        this.dx = dx;
        this.dy = dy;
        this.dz = dz;
        this.strength = strength;
    }

    /**
     * 1D projection of the same procedural triple Form/Limb apply to masks.
     * Using only {@link #dx} ({@code sin}) zeros at tick 0; including
     * {@link #dy}/{@link #dz} keeps Replay numeric channels in motion like
     * Form translate (where {@code cos} already offsets at t=0).
     */
    public float scalarWave()
    {
        return this.dx + this.dy + this.dz;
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
        float strength = amount * envelope;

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
        float phase = stackIndex < 0 ? 0F : stackIndex * 2.3999632F;
        float angle = tick * speed + phase;
        float dx = (float) Math.sin(angle);
        float dy = (float) (Math.cos(angle) * 0.5F);
        float dz = (float) (Math.sin(angle * 0.5F) * 0.5F);

        return new ModifierReplayShakeSample(dx, dy, dz, strength);
    }
}
