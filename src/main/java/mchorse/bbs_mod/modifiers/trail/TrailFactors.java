package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * The factors that scale the opacity of every copy of a Trail as a whole: the fade of the Trail being enabled or disabled
 * and the envelope. Zero-UI.
 */
public final class TrailFactors
{
    private TrailFactors()
    {
    }

    /**
     * Factor on the opacity of every copy of a Trail: the fade of the enabled switch (1 when it is enabled, 0 when it is
     * not, and the transition for a few ticks after a keyed {@code enabled} changed) times the envelope. A Trail that is
     * disabled but still fading out counts as active, so the adapters keep drawing it; one with the envelope at 0 does not.
     */
    public static double master(TrailModifier trail, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        double enabled = enabledFactor(trail, context, maps, tick);

        return enabled <= 0D ? 0D : enabled * envelope(trail, context, maps, tick);
    }

    /** The envelope at a tick (keyed, driven by rules, or the stored value), kept between 0 and 1. */
    public static double envelope(TrailModifier trail, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        double value = ModifierParamResolver.resolveFloatHost(context, maps, trail.instanceId.get(), "envelope", tick, trail.envelope.get());

        return Double.isNaN(value) ? 1D : Math.max(0D, Math.min(1D, value));
    }

    private static double enabledFactor(TrailModifier trail, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        String id = trail.instanceId.get();

        /* The eye button wins over the keys of enabled, with no fade. */
        if (trail.muted.get())
        {
            return 0D;
        }

        boolean enabled = ModifierParamResolver.resolveBooleanHost(context, maps, id, "enabled", tick, trail.enabled.get());

        if (maps == null)
        {
            return enabled ? 1D : 0D;
        }

        KeyframeChannel<?> keys = maps.get(ModifierKeyframePaths.path(id, maps.getActiveBank(id), "enabled"));

        if (keys == null || keys.isEmpty())
        {
            return enabled ? 1D : 0D;
        }

        TrailSettings settings = trail.settings(context, maps, tick);
        double length = ModifierParamResolver.resolveFloatHost(context, maps, id, "enabled_transition", tick, trail.enabledTransition.get());

        return TrailTransition.enabledFactor(
            (t) -> ModifierParamResolver.resolveBoolean(context, maps, null, id, "enabled", (float) t, trail.enabled.get()),
            tick, length, settings.entryCurve(), settings.exitCurve()
        );
    }
}
