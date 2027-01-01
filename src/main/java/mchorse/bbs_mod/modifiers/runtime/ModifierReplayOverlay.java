package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.effects.IChannelModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.overlay.OverlayTextureLayers;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierTargetOverrides;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleHost;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.utils.pose.Pose;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

/**
 * Additive Replay/Properties overlays for Shake (and future types via the same
 * hooks). Never writes keyframes — mutates runtime / pose copies only.
 */
public final class ModifierReplayOverlay
{
    public static final float APPLY_EPSILON = ModifierChannelOverlay.APPLY_EPSILON;
    public static final float BOOL_THRESHOLD = ModifierChannelOverlay.BOOL_THRESHOLD;

    /**
     * Player / replay keyframe channel ids that map onto {@link IEntity}
     * (sheet id == binding {@code targetPath}, scalar channel {@code *}).
     */
    private static final Set<String> ENTITY_SCALAR_TRACKS = Set.of(
        "x", "y", "z",
        "vX", "vY", "vZ",
        "yaw", "pitch", "headYaw", "bodyYaw",
        "sneaking", "sprinting", "grounded", "fall", "damage",
        "stick_lx", "stick_ly", "stick_rx", "stick_ry",
        "trigger_l", "trigger_r",
        "extra1_x", "extra1_y", "extra2_x", "extra2_y"
    );

    private static final String[] POSE_LEAVES = {"pose", "pose_overlay"};

    /** The tracks of the entity transform that a Replay modifier may move (the rest of the entity belongs to the engine or to the player). */
    private static final Set<String> TRANSFORM_TRACKS = Set.of("x", "y", "z", "yaw", "pitch", "headYaw", "bodyYaw");

    private ModifierReplayOverlay()
    {
    }

    /**
     * The transform tracks of the entity (position and angles) that an active Replay modifier is bound to. Empty when none is: then
     * nothing should write the transform of the entity, which is left to the keyframes of the film, the engine (walking animations) or
     * the player (actor control).
     */
    public static Set<String> entityTransformTracks(ModifierStack formModifiers, ModifierStack contextModifiers)
    {
        Set<String> tracks = new HashSet<>();

        if (!ModifiersFeatures.isEnabled())
        {
            return tracks;
        }

        for (Modifier modifier : ModifierEvaluationOrder.merge(formModifiers, contextModifiers))
        {
            if (!(modifier instanceof IChannelModifier) || modifier.isMuted())
            {
                continue;
            }

            for (ModifierReplayBinding binding : modifier.replayBindings.getAllTyped())
            {
                if (binding.getKind() == ModifierReplayBindingKind.NUMERIC_TRACK && TRANSFORM_TRACKS.contains(binding.targetPath.get()))
                {
                    tracks.add(binding.targetPath.get());
                }
            }
        }

        return tracks;
    }

    /**
     * Additive Shake delta for a film replay numeric track id (e.g.
     * {@code bodyYaw}). Use when the consumer interpolates the channel itself
     * instead of going through {@link #applyEntityChannelOverlays}.
     */
    public static float overlayNumericTrack(
        String trackId,
        float base,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack formModifiers,
        ModifierStack contextModifiers
    )
    {
        return overlayNumericTrack(trackId, base, context, maps, tick, formModifiers, contextModifiers, null);
    }

    /**
     * Same as above, with the tick each modifier is evaluated at ({@code ticks}, identity keys; the
     * modifiers it lacks use {@code tick}): the ones after a Trail read the current tick.
     */
    public static float overlayNumericTrack(
        String trackId,
        float base,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack formModifiers,
        ModifierStack contextModifiers,
        Map<Modifier, Float> ticks
    )
    {
        return overlayNumericTrack(trackId, base, context, maps, tick, formModifiers, contextModifiers, ticks, InstanceContext.ROOT);
    }

    /**
     * Same as above for a copy of a generator: the Variables rules see its instance ({@code var.index}, {@code var.count}) and
     * {@code tick} is the time the copy shows.
     */
    public static float overlayNumericTrack(
        String trackId,
        float base,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack formModifiers,
        ModifierStack contextModifiers,
        Map<Modifier, Float> ticks,
        InstanceContext instance
    )
    {
        return (float) resolveNumericTrackValue(
            trackId, base, context, maps, tick, formModifiers, contextModifiers, ticks, instance
        );
    }

    /**
     * Sum of Replay-scope Shake deltas for {@code trackId}. Returns {@code 0}
     * when modifiers are off or no matching numeric binding exists.
     */
    public static float resolveNumericTrackDelta(
        String trackId,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack formModifiers,
        ModifierStack contextModifiers
    )
    {
        return resolveNumericTrackDelta(trackId, context, maps, tick, formModifiers, contextModifiers, null);
    }

    /**
     * Same as above, with the tick each modifier is evaluated at ({@code ticks}, identity keys; the
     * modifiers it lacks use {@code tick}).
     */
    public static float resolveNumericTrackDelta(
        String trackId,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack formModifiers,
        ModifierStack contextModifiers,
        Map<Modifier, Float> ticks
    )
    {
        return resolveNumericTrackDelta(trackId, context, maps, tick, formModifiers, contextModifiers, ticks, InstanceContext.ROOT);
    }

    /**
     * Same as above for a copy of a generator: the offset the stack makes to a channel whose base is 0 (what a Shake adds). A modifier
     * that sets the value (Replace) has no offset to give: ask for the value with {@link #resolveNumericTrackValue}.
     */
    public static float resolveNumericTrackDelta(
        String trackId,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack formModifiers,
        ModifierStack contextModifiers,
        Map<Modifier, Float> ticks,
        InstanceContext instance
    )
    {
        return (float) resolveNumericTrackValue(trackId, 0D, context, maps, tick, formModifiers, contextModifiers, ticks, instance);
    }

    /**
     * The value of a numeric replay track after the stack: {@code base} folded through the modifiers in stack order (an addition adds,
     * a Replace mixes toward its value). The rules are prepared for the instance at the present (the lag of the copy is added to
     * {@code tick}, the time it shows), as in the pose walk. {@code base} itself when modifiers are off.
     */
    public static double resolveNumericTrackValue(
        String trackId,
        double base,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack formModifiers,
        ModifierStack contextModifiers,
        Map<Modifier, Float> ticks,
        InstanceContext instance
    )
    {
        if (!ModifiersFeatures.isEnabled() || trackId == null || trackId.isEmpty() || context == null)
        {
            return base;
        }

        double[] value = new double[] {base};
        List<Modifier> ordered = ModifierEvaluationOrder.merge(formModifiers, contextModifiers);
        ModifierRuleHost.prepareForInstance(maps, context, tick, ordered, instance);
        foldNumericTrack(trackId, ordered, context, maps, tick, value, ticks, instance);
        debugDelta(trackId, instance, instance, tick, (float) (value[0] - base));

        return value[0];
    }

    /**
     * Several numeric tracks of one entity at one tick and one instance: the stack is merged and the Variables rules are prepared
     * <b>once</b> (the rules of an instance at a tick do not depend on the track), and each track only walks the modifiers. The same
     * numbers as calling {@link #overlayNumericTrack} for each track, which prepared the rules again every time (seven times per
     * copy of a Trail or an Array for the seven channels of an entity).
     */
    public static final class TrackBatch
    {
        private final List<Modifier> ordered;
        private final ModifierKeyframeContext context;
        private final ModifierKeyframeMaps maps;
        private final float tick;
        private final Map<Modifier, Float> ticks;
        private final InstanceContext instance;

        private TrackBatch(List<Modifier> ordered, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick, Map<Modifier, Float> ticks, InstanceContext instance)
        {
            this.ordered = ordered;
            this.context = context;
            this.maps = maps;
            this.tick = tick;
            this.ticks = ticks;
            this.instance = instance;
        }

        /** The value of a track with the deltas of the modifiers added; the base itself when modifiers are off. */
        public float overlay(String trackId, float base)
        {
            if (this.ordered == null || trackId == null || trackId.isEmpty())
            {
                return base;
            }

            double[] value = new double[] {base};

            foldNumericTrack(trackId, this.ordered, this.context, this.maps, this.tick, value, this.ticks, this.instance);

            return (float) value[0];
        }
    }

    /** Prepares the stack and the rules for a batch of tracks; see {@link TrackBatch}. */
    public static TrackBatch batch(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack formModifiers,
        ModifierStack contextModifiers,
        Map<Modifier, Float> ticks,
        InstanceContext instance
    )
    {
        if (!ModifiersFeatures.isEnabled() || context == null)
        {
            return new TrackBatch(null, context, maps, tick, ticks, instance);
        }

        List<Modifier> ordered = ModifierEvaluationOrder.merge(formModifiers, contextModifiers);

        ModifierRuleHost.prepareForInstance(maps, context, tick, ordered, instance);

        return new TrackBatch(ordered, context, maps, tick, ticks, instance);
    }

    /**
     * After {@code ReplayKeyframes.apply}, overlay player-channel Shake bindings
     * onto the entity (position / rotation / sticks). Form property bindings stay
     * on {@link #applyPropertyOverlays}.
     */
    public static void applyEntityChannelOverlays(
        IEntity entity,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack formModifiers,
        ModifierStack contextModifiers
    )
    {
        ModifierEntityChannelOverlay.apply(entity, context, maps, tick, formModifiers, contextModifiers);
    }

    /**
     * After form properties are applied for this tick, overlay numeric / shape-key
     * / bool / int Replay bindings onto runtime values.
     *
     * <p>{@code form} is the root of the tree. Every form walks its own stack with
     * paths relative to itself; the context stack belongs to the root, so it is
     * walked once, with paths relative to the root (they can reach nested forms,
     * e.g. {@code 0/transform}).
     */
    public static void applyPropertyOverlays(
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers
    )
    {
        /* A pass starts with no texture layers; the preview of the form editor takes away the ones of the state it showed */
        if (form != null && context != null)
        {
            OverlayTextureLayers.clear(form, context == ModifierKeyframeContext.FILM_REPLAY ? ValueLink.Layer.REPLAY : ValueLink.Layer.STATE);
        }

        stackPropertyOverlays(form, context, maps, tick, contextModifiers);
    }

    /**
     * {@link #applyPropertyOverlays} over the texture layers already there: the animation states of a form run one after another,
     * each on top of the ones before it, and take their layers away together once the form is drawn.
     */
    public static void stackPropertyOverlays(
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers
    )
    {
        if (!ModifiersFeatures.isEnabled() || form == null || context == null)
        {
            return;
        }

        List<Modifier> ordered = ModifierEvaluationOrder.merge(form.modifiers, contextModifiers);

        ModifierRuleHost.prepareForInstance(maps, context, tick, ordered, form.modifierPlayback.getInstance());
        applyFormOverlays(form, ordered, ordered, form.modifierPlayback.getInstance(), contextModifiers, context, maps, tick);
    }

    /**
     * @param own      the modifiers of the form, with the context stack when it is the one it is walked with
     * @param ruled    every modifier its rules are worked out with: the ones of what it hangs from, and its own. They are prepared already
     * @param instance the one of the form the walk started at
     * @param host     the context stack of the whole tree: it decides the time in the nested forms too
     */
    private static void applyFormOverlays(
        Form form,
        List<Modifier> own,
        List<Modifier> ruled,
        InstanceContext instance,
        ModifierStack host,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        walkPropertyStack(
            form, own, ModifierStackWalk.timeline(form, host, context, maps), context, maps, tick
        );

        for (BodyPart part : form.parts.getAllTyped())
        {
            Form child = part.getForm();

            if (child == null)
            {
                continue;
            }

            List<Modifier> modifiers = child.modifiers.getAllTyped();

            if (modifiers.isEmpty())
            {
                applyFormOverlays(child, modifiers, ruled, instance, host, context, maps, tick);

                continue;
            }

            ModifierOverrides rules = maps == null ? null : maps.getEvaluationOverrides();
            List<Modifier> all = new ArrayList<>(ruled);

            all.addAll(modifiers);
            ModifierRuleHost.prepareForInstance(maps, context, tick, all, instance);
            applyFormOverlays(child, modifiers, all, instance, host, context, maps, tick);

            if (maps != null)
            {
                maps.setEvaluationOverrides(rules);
            }
        }
    }

    /**
     * Pose-track Replay bindings onto an ephemeral pose copy (shared mask for
     * all selected bones; multi-binding additive).
     *
     * @param hostPath stable path prefix from the stack owner to the form that owns
     *                 {@code pose} ({@code ""} for the owner itself); only
     *                 bindings addressing that form's pose apply
     */
    public static void applyPoseBindings(
        Pose pose,
        ShakeModifier shake,
        ModifierReplayShakeSample sample,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        String hostPath
    )
    {
        ModifierShakeReplayBindings.applyPoseBindings(pose, shake, sample, context, maps, tick, hostPath);
    }

    /** The Shake's part of the form-property overlay: its form-value and numeric bindings. */
    public static void applyShakeProperties(ShakeModifier shake, Form form, ModifierEnv env)
    {
        ModifierShakeReplayBindings.applyShakeProperties(shake, form, env);
    }

    private static void walkPropertyStack(
        Form form,
        List<Modifier> stack,
        ModifierTimeline timeline,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        /* A Trail copy: the modifiers after the Trail read the current tick, the ones before it the copy's. */
        ModifierClock clock = new ModifierClock(
            new ModifierEnv(tick, context, maps, form.modifierPlayback.getInstance()), form.modifierPlayback.getModifierTicks(), timeline, TimeTarget.MODIFIER
        );

        for (Modifier modifier : stack)
        {
            if (modifier instanceof IChannelModifier effect)
            {
                ModifierEnv env = clock.envOf(modifier).withFade(form.modifierPlayback.fadeOf(modifier));

                if (ModifierGate.open(modifier, env))
                {
                    effect.overlayFormProperties(form, env);
                }
            }
        }
    }

    public static float resolveChannelWeight(
        ModifierReplayBinding binding,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        float tick,
        String channelId
    )
    {
        if (!binding.channels.get().contains(channelId) && !binding.channels.get().contains("*"))
        {
            return 0F;
        }

        String path = ModifierKeyframePaths.replayChannelPath(instanceId, binding.bindingId.get(), channelId);
        float keyed = ModifierKeyframeResolver.resolveFloat(context, maps, path, tick, 1F);

        return ModifierTargetOverrides.applyChannelWeight(maps, instanceId, binding.bindingId.get(), channelId, keyed);
    }

    public static float resolveBoneWeight(
        ModifierReplayBinding binding,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        float tick,
        String bone
    )
    {
        String path = ModifierKeyframePaths.replayBonePath(
            instanceId, binding.bindingId.get(), bone
        );
        float keyed = ModifierKeyframeResolver.resolveFloat(context, maps, path, tick, 1F);

        return ModifierTargetOverrides.applyBoneWeight(maps, instanceId, binding.bindingId.get(), bone, keyed);
    }

    public static ToDoubleFunction<String> poseMaskWeights(
        ModifierReplayBinding binding,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        float tick,
        List<String> defaults
    )
    {
        Set<String> selected = binding.channels.get();
        Set<String> effective = selected == null || selected.isEmpty()
            ? Set.copyOf(defaults)
            : selected;

        return (componentId) ->
        {
            if (componentId == null || !effective.contains(componentId))
            {
                return 0D;
            }

            String path = ModifierKeyframePaths.replayMaskPath(
                instanceId, binding.bindingId.get(), componentId
            );
            float keyed = ModifierKeyframeResolver.resolveFloat(context, maps, path, tick, 1F);

            return ModifierTargetOverrides.applyMaskWeight(maps, instanceId, binding.bindingId.get(), componentId, keyed);
        };
    }

    public static List<String> poseMaskDefaults(Modifier modifier)
    {
        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

        return type == null
            ? ModifierTransformComponent.SHAKE_DEFAULT_IDS
            : type.getDefaultComponentMask();
    }

    /**
     * Whether {@code path} addresses the pose of the form at {@code hostPath}
     * (stable path prefix from the stack owner, {@code ""} for the owner). An empty
     * path means the owner's own pose.
     */
    public static boolean matchesPoseTargetPath(String path, String hostPath)
    {
        String prefix = hostPath == null ? "" : hostPath;

        if (path == null || path.isEmpty())
        {
            return prefix.isEmpty();
        }

        for (String leaf : POSE_LEAVES)
        {
            if (path.equals(prefix + leaf))
            {
                return true;
            }
        }

        return false;
    }

    /** The Shake's contribution to a numeric replay track: its numeric-track bindings aimed at it. */
    public static double shakeTrackDelta(ShakeModifier shake, String trackId, ModifierEnv env)
    {
        return ModifierShakeReplayBindings.shakeTrackDelta(shake, trackId, env);
    }

    /* Diagnostic (BBS_DEBUG_RULES=true): prints when the offset of a track for an instance becomes zero or non-zero. */
    private static final boolean DEBUG_DELTAS = Boolean.getBoolean("bbs.debug.rules") || "true".equalsIgnoreCase(System.getenv("BBS_DEBUG_RULES"));
    private static final Map<String, Boolean> DEBUG_ZERO = new HashMap<>();

    private static void debugDelta(String trackId, InstanceContext asked, InstanceContext seen, float tick, float delta)
    {
        if (!DEBUG_DELTAS)
        {
            return;
        }

        boolean zero = Math.abs(delta) < APPLY_EPSILON;
        String key = trackId + "@" + asked.getIndex() + "/" + asked.getCount();

        Boolean previous = DEBUG_ZERO.put(key, zero);

        if (previous != null && previous == zero)
        {
            return;
        }

        String caller = StackWalker.getInstance().walk((frames) -> frames
            .map((frame) -> frame.getClassName().substring(frame.getClassName().lastIndexOf('.') + 1) + "." + frame.getMethodName())
            .filter((name) -> !name.startsWith("ModifierReplayOverlay"))
            .limit(2)
            .collect(Collectors.joining(" < ")));

        System.out.println("[rules] track " + trackId + " for instance " + asked.getIndex() + "/" + asked.getCount() + " (rules saw "
            + seen.getIndex() + "/" + seen.getCount() + ") at tick " + tick + " -> offset " + (zero ? "ZERO" : delta) + "  (from " + caller + ")");
    }

    private static void foldNumericTrack(
        String trackId,
        List<Modifier> stack,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        double[] value,
        Map<Modifier, Float> ticks,
        InstanceContext instance
    )
    {
        if (stack.isEmpty() || !ENTITY_SCALAR_TRACKS.contains(trackId))
        {
            return;
        }

        ModifierClock clock = new ModifierClock(
            new ModifierEnv(tick, context, maps, instance), ticks, ModifierTimeline.of(stack, context, maps), TimeTarget.channel(trackId)
        );

        for (Modifier modifier : stack)
        {
            if (modifier instanceof IChannelModifier effect)
            {
                ModifierEnv env = clock.envOf(modifier);

                if (ModifierGate.open(modifier, env))
                {
                    value[0] = effect.applyReplayTrack(trackId, value[0], env);
                }
            }
        }
    }
}
