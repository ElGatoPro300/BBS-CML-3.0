package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.effects.IChannelModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.keyframes.ModifierPhaseExtras;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierClipBindingEligibility;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.overrides.ModifierOwnTime;
import mchorse.bbs_mod.modifiers.overrides.ModifierTargetOverrides;
import mchorse.bbs_mod.modifiers.step.StepTimeline;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleHost;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeOverlayChannels;

import java.util.List;
import java.util.Set;

/**
 * Additive CLIP-scope Shake overlays on embed numeric tracks. Runtime sample
 * only — never writes {@link KeyframeChannel} keys. Strength uses film tick
 * {@code T} ({@link ModifierKeyframeContext#FILM_CLIP} maps); base curves use
 * clip-relative tick.
 *
 * <p>Applies only when the binding’s {@code clipId} matches {@link Clip#uid}
 * and the film tick is inside that clip’s range.</p>
 */
public final class ModifierClipOverlay
{
    private ModifierClipOverlay()
    {
    }

    public static Film resolveFilm(ClipContext<?, ?> context)
    {
        if (context == null || context.clips == null)
        {
            return null;
        }

        return context.clips.getParent() instanceof Film film ? film : null;
    }

    /** Film / modifiers-timeline tick ({@code floorTicks + transition}). */
    public static float filmTick(ClipContext<?, ?> context)
    {
        if (context == null)
        {
            return 0F;
        }

        return context.ticks + context.transition;
    }

    /**
     * The clip-relative tick a numeric track of a clip is read at: the tick itself, or a stepped one when a Step Interpolation
     * of the clip workspace covers that track (the group of the clip tracks, or a binding on it). The Step steps the film
     * time; the clip-relative tick is moved by the same amount, so the clip keeps its own start. The tick of a clip that the
     * film tick is not inside, or of a film with no Step, is returned as it is.
     */
    public static float trackTick(ClipContext<?, ?> context, Clip clip, String trackId, float clipRelativeTick)
    {
        if (!ModifiersFeatures.isEnabled() || clip == null || trackId == null || trackId.isEmpty())
        {
            return clipRelativeTick;
        }

        Film film = resolveFilm(context);

        if (film == null || film.clipModifiers == null || film.clipModifiers.size() == 0)
        {
            return clipRelativeTick;
        }

        List<Modifier> ordered = film.clipModifiers.getAllTyped();

        if (!StepTimeline.hasStep(ordered))
        {
            return clipRelativeTick;
        }

        float filmTick = filmTick(context);
        String clipUid = clip.uid.get();

        if (clipUid == null || clipUid.isEmpty() || !clip.isInside((int) Math.floor(filmTick)))
        {
            return clipRelativeTick;
        }

        ModifierKeyframeMaps maps = film.clipModifierKeyframes;

        ModifierRuleHost.prepare(maps, ModifierKeyframeContext.FILM_CLIP, filmTick, ordered);

        float stepped = StepTimeline.clipTime(ordered, null, ModifierKeyframeContext.FILM_CLIP, maps, clipUid, trackId, filmTick);

        return clipRelativeTick - (filmTick - stepped);
    }

    public static float overlayFloat(
        ClipContext<?, ?> context,
        Clip clip,
        String trackId,
        float base
    )
    {
        return (float) resolveValue(resolveFilm(context), clip, trackId, filmTick(context), base);
    }

    public static double overlayDouble(
        ClipContext<?, ?> context,
        Clip clip,
        String trackId,
        double base
    )
    {
        return resolveValue(resolveFilm(context), clip, trackId, filmTick(context), base);
    }

    /**
     * Interpolate a double channel then add CLIP Shake delta (when enabled).
     */
    public static double sampleDouble(
        ClipContext<?, ?> context,
        Clip clip,
        KeyframeChannel<Double> channel,
        float clipRelativeTick
    )
    {
        if (channel == null)
        {
            return 0D;
        }

        double base = channel.interpolate(trackTick(context, clip, channel.getId(), clipRelativeTick));

        return overlayDouble(context, clip, channel.getId(), base);
    }

    public static float sampleFloat(
        ClipContext<?, ?> context,
        Clip clip,
        KeyframeChannel<Double> channel,
        float clipRelativeTick
    )
    {
        return (float) sampleDouble(context, clip, channel, clipRelativeTick);
    }

    public static boolean overlayBoolean(
        ClipContext<?, ?> context,
        Clip clip,
        String trackId,
        boolean base
    )
    {
        double overlaid = overlayDouble(context, clip, trackId, base ? 1D : 0D);

        return overlaid >= KeyframeOverlayChannels.BOOL_THRESHOLD;
    }

    public static int overlayInt(
        ClipContext<?, ?> context,
        Clip clip,
        String trackId,
        int base
    )
    {
        return Math.round((float) overlayDouble(context, clip, trackId, base));
    }

    public static boolean sampleBoolean(
        ClipContext<?, ?> context,
        Clip clip,
        KeyframeChannel<Boolean> channel,
        float clipRelativeTick,
        boolean fallback
    )
    {
        if (channel == null)
        {
            return fallback;
        }

        boolean base = channel.isEmpty()
            ? fallback
            : channel.interpolate(trackTick(context, clip, channel.getId(), clipRelativeTick), fallback);

        return overlayBoolean(context, clip, channel.getId(), base);
    }

    /**
     * {@code base} folded through the Clip-workspace modifiers for {@code trackId} on {@code clip}, in stack order (an addition adds, a
     * Replace mixes toward its value). {@code base} itself when nothing applies.
     */
    public static double resolveValue(Film film, Clip clip, String trackId, float filmTick, double base)
    {
        if (!ModifiersFeatures.isEnabled()
            || film == null
            || clip == null
            || trackId == null
            || trackId.isEmpty())
        {
            return base;
        }

        String clipUid = clip.uid.get();

        if (clipUid == null || clipUid.isEmpty())
        {
            return base;
        }

        /* Match Clips.getClips(int) inclusion. */
        if (!clip.isInside((int) Math.floor(filmTick)))
        {
            return base;
        }

        ModifierStack stack = film.clipModifiers;
        ModifierKeyframeMaps maps = film.clipModifierKeyframes;

        if (stack == null || stack.size() == 0)
        {
            return base;
        }

        double value = base;

        ModifierRuleHost.prepare(maps, ModifierKeyframeContext.FILM_CLIP, filmTick, stack.getAllTyped());

        ModifierEnv env = new ModifierEnv(filmTick, ModifierKeyframeContext.FILM_CLIP, maps, InstanceContext.ROOT);

        List<Modifier> ordered = stack.getAllTyped();
        boolean steps = StepTimeline.hasStep(ordered);

        for (Modifier modifier : ordered)
        {
            if (modifier instanceof IChannelModifier effect)
            {
                /* A rule on the time of the modifier replaces or shifts the tick it reads its own keys at, before the Step snaps it */
                float at = ModifierOwnTime.resolveHost(maps, modifier.instanceId.get(), filmTick);

                /* The modifiers after a Step read the stepped time of that clip track */
                ModifierEnv own = steps
                    ? env.withTick(StepTimeline.clipTime(ordered, modifier, ModifierKeyframeContext.FILM_CLIP, maps, clipUid, trackId, at))
                    : at == filmTick ? env : env.withTick(at);

                value = effect.applyClipTrack(clipUid, trackId, value, own);
            }
        }

        return value;
    }

    /** The Shake's contribution to a numeric channel of a clip: its clip-track bindings aimed at it (Clip scope only). */
    public static double shakeClipDelta(ShakeModifier shake, String clipUid, String trackId, ModifierEnv env)
    {
        ModifierKeyframeMaps maps = env.maps();
        float filmTick = env.tick();
        double total = 0D;

        if (shake.targetFilter.getScope() != ModifierScope.CLIP)
        {
            return 0D;
        }

        ModifierReplayShakeSample sample = ModifierReplayShakeSample.resolve(
            shake, ModifierKeyframeContext.FILM_CLIP, maps, filmTick
        );

        if (sample == null)
        {
            return 0D;
        }

        String instanceId = shake.instanceId.get();
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);

        for (ModifierReplayBinding binding : shake.replayBindings.getAllTyped())
        {
            if (binding.getKind() != ModifierReplayBindingKind.CLIP_NUMERIC_TRACK)
            {
                continue;
            }

            if (!clipUid.equals(binding.clipId.get()))
            {
                continue;
            }

            if (!ModifierClipBindingEligibility.matchesTrack(binding.targetPath.get(), trackId))
            {
                continue;
            }

            Set<String> selected = binding.channels.get();

            if (selected == null || selected.isEmpty())
            {
                continue;
            }

            if (!selected.contains(KeyframeOverlayChannels.SCALAR)
                && !selected.contains(trackId))
            {
                continue;
            }

            String weightChannel = selected.contains(KeyframeOverlayChannels.SCALAR)
                ? KeyframeOverlayChannels.SCALAR
                : trackId;
            float weight = resolveChannelWeight(
                binding, maps, instanceId, bank, filmTick, weightChannel
            );

            if (weight <= ModifierChannelOverlay.APPLY_EPSILON)
            {
                continue;
            }

            float phaseExtra = ModifierPhaseExtras.resolveBinding(
                ModifierKeyframeContext.FILM_CLIP,
                maps,
                instanceId,
                binding.bindingId.get(),
                filmTick
            );
            ModifierReplayShakeSample local = sample.withPhaseExtra(phaseExtra);

            total += ModifierChannelOverlay.scaledDelta(
                local.scalarWave(), local.strength, weight
            );
        }

        return total;
    }

    public static float resolveChannelWeight(
        ModifierReplayBinding binding,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
        float tick,
        String channelId
    )
    {
        if (!binding.channels.get().contains(channelId)
            && !binding.channels.get().contains(KeyframeOverlayChannels.SCALAR))
        {
            return 0F;
        }

        String path = ModifierKeyframePaths.replayChannelPath(
            instanceId, bank, binding.bindingId.get(), channelId
        );

        float keyed = ModifierKeyframeResolver.resolveFloat(
            ModifierKeyframeContext.FILM_CLIP, maps, path, tick, 1F
        );

        return ModifierTargetOverrides.applyChannelWeight(maps, instanceId, binding.bindingId.get(), channelId, keyed);
    }
}
