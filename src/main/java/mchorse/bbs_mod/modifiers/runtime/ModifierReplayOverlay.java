package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.FormPropertyPaths;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.effects.IChannelModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.formula.FormulaModifier;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.keyframes.ModifierPhaseExtras;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.overrides.ModifierOwnTime;
import mchorse.bbs_mod.modifiers.overrides.ModifierTargetOverrides;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.step.StepTimeline;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleHost;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.keyframes.factories.IOverlayChannelProvider;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeOverlayChannels;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
            if (!(modifier instanceof ShakeModifier || modifier instanceof FormulaModifier) || modifier.isMuted())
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
        if (!ModifiersFeatures.isEnabled() || entity == null || context == null)
        {
            return;
        }

        double x = entity.getX();
        double y = entity.getY();
        double z = entity.getZ();
        double nx = fold("x", x, context, maps, tick, formModifiers, contextModifiers);
        double ny = fold("y", y, context, maps, tick, formModifiers, contextModifiers);
        double nz = fold("z", z, context, maps, tick, formModifiers, contextModifiers);
        double prevX = entity.getPrevX();
        double prevY = entity.getPrevY();
        double prevZ = entity.getPrevZ();
        double nPrevX = fold("x", prevX, context, maps, tick - 1F, formModifiers, contextModifiers);
        double nPrevY = fold("y", prevY, context, maps, tick - 1F, formModifiers, contextModifiers);
        double nPrevZ = fold("z", prevZ, context, maps, tick - 1F, formModifiers, contextModifiers);

        if (changed(x, nx) || changed(y, ny) || changed(z, nz) || changed(prevX, nPrevX) || changed(prevY, nPrevY) || changed(prevZ, nPrevZ))
        {
            entity.setPosition(nx, ny, nz);
            entity.setPrevX(nPrevX);
            entity.setPrevY(nPrevY);
            entity.setPrevZ(nPrevZ);
        }

        double vX = entity.getVelocity().x;
        double vY = entity.getVelocity().y;
        double vZ = entity.getVelocity().z;
        double nvX = fold("vX", vX, context, maps, tick, formModifiers, contextModifiers);
        double nvY = fold("vY", vY, context, maps, tick, formModifiers, contextModifiers);
        double nvZ = fold("vZ", vZ, context, maps, tick, formModifiers, contextModifiers);

        if (changed(vX, nvX) || changed(vY, nvY) || changed(vZ, nvZ))
        {
            entity.setVelocity((float) nvX, (float) nvY, (float) nvZ);
        }

        overlayEntityAngle(entity, "yaw", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityAngle(entity, "pitch", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityAngle(entity, "headYaw", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityAngle(entity, "bodyYaw", context, maps, tick, formModifiers, contextModifiers);

        double fall = entity.getFallDistance();
        double nFall = fold("fall", fall, context, maps, tick, formModifiers, contextModifiers);

        if (changed(fall, nFall))
        {
            entity.setFallDistance((float) nFall);
        }

        int hurt = entity.getHurtTimer();
        double nHurt = fold("damage", hurt, context, maps, tick, formModifiers, contextModifiers);

        if (changed(hurt, nHurt))
        {
            entity.setHurtTimer((int) Math.round(nHurt));
        }

        overlayEntityStick(entity, 0, "stick_lx", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityStick(entity, 1, "stick_ly", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityStick(entity, 2, "stick_rx", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityStick(entity, 3, "stick_ry", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityStick(entity, 4, "trigger_l", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityStick(entity, 5, "trigger_r", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityStick(entity, 6, "extra1_x", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityStick(entity, 7, "extra1_y", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityStick(entity, 8, "extra2_x", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityStick(entity, 9, "extra2_y", context, maps, tick, formModifiers, contextModifiers);
    }

    private static double fold(
        String trackId,
        double base,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack formModifiers,
        ModifierStack contextModifiers
    )
    {
        return resolveNumericTrackValue(trackId, base, context, maps, tick, formModifiers, contextModifiers, null, InstanceContext.ROOT);
    }

    private static boolean changed(double before, double after)
    {
        return Math.abs(after - before) > APPLY_EPSILON;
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
        if (!ModifiersFeatures.isEnabled() || form == null || context == null)
        {
            return;
        }

        ModifierRuleHost.prepareForInstance(
            maps, context, tick, ModifierEvaluationOrder.merge(form.modifiers, contextModifiers), form.modifierPlayback.getInstance()
        );
        applyFormOverlays(form, contextModifiers, context, maps, tick);
    }

    private static void applyFormOverlays(
        Form form,
        ModifierStack contextModifiers,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        walkPropertyStack(
            form, ModifierEvaluationOrder.merge(form.modifiers, contextModifiers), context, maps, tick
        );

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                applyFormOverlays(part.getForm(), null, context, maps, tick);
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
        if (pose == null || shake == null || sample == null || pose.transforms.isEmpty())
        {
            return;
        }

        String instanceId = shake.instanceId.get();
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);
        List<String> defaults = poseMaskDefaults(shake);

        for (ModifierReplayBinding binding : shake.replayBindings.getAllTyped())
        {
            if (binding.getKind() != ModifierReplayBindingKind.POSE_TRACK)
            {
                continue;
            }

            if (!matchesPoseTargetPath(binding.targetPath.get(), hostPath))
            {
                continue;
            }

            Set<String> bones = binding.bones.get();

            if (bones == null || bones.isEmpty())
            {
                continue;
            }

            ToDoubleFunction<String> maskWeights = poseMaskWeights(
                binding, context, maps, instanceId, bank, tick, defaults
            );

            String bindingId = binding.bindingId.get();

            for (Map.Entry<String, PoseTransform> entry : pose.transforms.entrySet())
            {
                String bone = entry.getKey();

                if (!bones.contains(bone))
                {
                    continue;
                }

                float boneW = resolveBoneWeight(binding, context, maps, instanceId, bank, tick, bone);
                float scale = sample.strength * boneW;

                if (scale <= APPLY_EPSILON)
                {
                    continue;
                }

                float phaseExtra = ModifierPhaseExtras.resolvePoseBoneExtra(
                    context, maps, instanceId, bindingId, bone, tick
                );
                ModifierReplayShakeSample local = sample.withPhaseExtra(phaseExtra);

                ModifierTransformShakeApply.apply(
                    entry.getValue(),
                    maskWeights,
                    local.dx * scale,
                    local.dy * scale,
                    local.dz * scale
                );
            }
        }
    }

    /** The Shake's part of the form-property overlay: its form-value and numeric bindings. */
    public static void applyShakeProperties(ShakeModifier shake, Form form, ModifierEnv env)
    {
        ModifierKeyframeContext context = env.keyContext();
        ModifierKeyframeMaps maps = env.maps();
        float tick = env.tick();

        ModifierReplayShakeSample sample = ModifierReplayShakeSample.resolve(
            shake, context, maps, tick
        );

        if (sample == null)
        {
            return;
        }

        String instanceId = shake.instanceId.get();
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);

        for (ModifierReplayBinding binding : shake.replayBindings.getAllTyped())
        {
            ModifierReplayBindingKind kind = binding.getKind();

            if (kind != ModifierReplayBindingKind.NUMERIC_TRACK
                && kind != ModifierReplayBindingKind.FORM_VALUE)
            {
                /* Pose bindings apply via ModifierPosePlayback. */
                continue;
            }

            applyNumericBinding(form, binding, sample, context, maps, instanceId, bank, tick);
        }
    }

    private static void walkPropertyStack(
        Form form,
        List<Modifier> stack,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        ModifierEnv env = new ModifierEnv(tick, context, maps, form.modifierPlayback.getInstance());
        /* A Trail copy: the modifiers after the Trail read the current tick, the ones before it the copy's. */
        Map<Modifier, Float> ticks = form.modifierPlayback.getModifierTicks();

        boolean steps = StepTimeline.hasStep(stack);

        for (Modifier modifier : stack)
        {
            if (modifier instanceof IChannelModifier effect)
            {
                float own = ticks == null ? tick : ticks.getOrDefault(modifier, tick);

                /* A rule on the time of the modifier replaces or shifts the tick it reads its own keys at, before the Step snaps it */
                own = ModifierOwnTime.resolveHost(maps, modifier.instanceId.get(), own);

                /* The modifiers after a Step read the stepped time of the form */
                if (steps)
                {
                    own = StepTimeline.formTime(stack, modifier, context, maps, own);
                }

                effect.overlayFormProperties(form, own == tick ? env : env.withTick(own));
            }
        }
    }

    @SuppressWarnings("rawtypes")
    private static void applyNumericBinding(
        Form form,
        ModifierReplayBinding binding,
        ModifierReplayShakeSample sample,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
        float tick
    )
    {
        String path = binding.targetPath.get();

        if (path == null || path.isEmpty())
        {
            return;
        }

        BaseValueBasic property = FormPropertyPaths.getProperty(form, path);

        if (property == null)
        {
            return;
        }

        IOverlayChannelProvider provider = KeyframeFactories.resolveOverlayProvider(property);

        if (provider == null || !provider.supportsKeyframeOverlay())
        {
            return;
        }

        /* FORM_DEFAULTS: always overlay from stored value so runtime does not
         * accumulate across frames. Film/state already refresh runtime via
         * FormProperties.applyProperties before this hook. */
        Object runtime = context == ModifierKeyframeContext.FORM_DEFAULTS
            ? property.getOriginalValue()
            : property.get();

        if (runtime == null)
        {
            return;
        }

        Set<String> selected = binding.channels.get();

        if (selected == null || selected.isEmpty())
        {
            return;
        }

        boolean allKeys = selected.contains(KeyframeOverlayChannels.SCALAR);
        float phaseExtra = ModifierPhaseExtras.resolveBinding(
            context, maps, instanceId, binding.bindingId.get(), tick
        );
        ModifierReplayShakeSample local = sample.withPhaseExtra(phaseExtra);
        Object next = ModifierChannelOverlay.applyShakeChannels(
            provider,
            runtime,
            selected,
            local,
            (channelId) -> resolveChannelWeight(
                binding,
                context,
                maps,
                instanceId,
                bank,
                tick,
                allKeys ? KeyframeOverlayChannels.SCALAR : channelId
            )
        );

        if (next != null && !Objects.equals(runtime, next))
        {
            property.setRuntimeValue(next);
        }
    }

    public static float resolveChannelWeight(
        ModifierReplayBinding binding,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
        float tick,
        String channelId
    )
    {
        if (!binding.channels.get().contains(channelId) && !binding.channels.get().contains("*"))
        {
            return 0F;
        }

        String path = ModifierKeyframePaths.replayChannelPath(instanceId, bank, binding.bindingId.get(), channelId);
        float keyed = ModifierKeyframeResolver.resolveFloat(context, maps, path, tick, 1F);

        return ModifierTargetOverrides.applyChannelWeight(maps, instanceId, binding.bindingId.get(), channelId, keyed);
    }

    public static float resolveBoneWeight(
        ModifierReplayBinding binding,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
        float tick,
        String bone
    )
    {
        String path = ModifierKeyframePaths.replayBonePath(
            instanceId, bank, binding.bindingId.get(), bone
        );
        float keyed = ModifierKeyframeResolver.resolveFloat(context, maps, path, tick, 1F);

        return ModifierTargetOverrides.applyBoneWeight(maps, instanceId, binding.bindingId.get(), bone, keyed);
    }

    public static ToDoubleFunction<String> poseMaskWeights(
        ModifierReplayBinding binding,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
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
                instanceId, bank, binding.bindingId.get(), componentId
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
        ModifierKeyframeContext context = env.keyContext();
        ModifierKeyframeMaps maps = env.maps();
        float tick = env.tick();
        double total = 0D;

        ModifierReplayShakeSample sample = ModifierReplayShakeSample.resolve(
            shake, context, maps, tick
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
            if (binding.getKind() != ModifierReplayBindingKind.NUMERIC_TRACK)
            {
                continue;
            }

            if (!trackId.equals(binding.targetPath.get()))
            {
                continue;
            }

            Set<String> selected = binding.channels.get();

            if (selected == null || selected.isEmpty())
            {
                continue;
            }

            if (!selected.contains(KeyframeOverlayChannels.SCALAR) && !selected.contains(trackId))
            {
                continue;
            }

            String weightChannel = selected.contains(KeyframeOverlayChannels.SCALAR)
                ? KeyframeOverlayChannels.SCALAR
                : trackId;
            float weight = resolveChannelWeight(
                binding, context, maps, instanceId, bank, tick, weightChannel
            );

            if (weight <= APPLY_EPSILON)
            {
                continue;
            }

            float phaseExtra = ModifierPhaseExtras.resolveBinding(
                context, maps, instanceId, binding.bindingId.get(), tick
            );
            ModifierReplayShakeSample local = sample.withPhaseExtra(phaseExtra);

            total += ModifierChannelOverlay.scaledDelta(
                local.scalarWave(), local.strength, weight
            );
        }

        return total;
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

        ModifierEnv env = new ModifierEnv(tick, context, maps, instance);
        boolean steps = StepTimeline.hasStep(stack);

        for (Modifier modifier : stack)
        {
            if (modifier instanceof IChannelModifier effect)
            {
                float own = ticks == null ? tick : ticks.getOrDefault(modifier, tick);

                /* A rule on the time of the modifier replaces or shifts the tick it reads its own keys at, before the Step snaps it */
                own = ModifierOwnTime.resolveHost(maps, modifier.instanceId.get(), own);

                /* The modifiers after a Step read the stepped time of that channel */
                if (steps)
                {
                    own = StepTimeline.channelTime(stack, modifier, context, maps, trackId, own);
                }

                value[0] = effect.applyReplayTrack(trackId, value[0], own == tick ? env : env.withTick(own));
            }
        }
    }

    private static void overlayEntityAngle(
        IEntity entity,
        String trackId,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack formModifiers,
        ModifierStack contextModifiers
    )
    {
        double current = angleOf(entity, trackId, false);
        double previous = angleOf(entity, trackId, true);
        double next = fold(trackId, current, context, maps, tick, formModifiers, contextModifiers);
        double nextPrev = fold(trackId, previous, context, maps, tick - 1F, formModifiers, contextModifiers);

        if (!changed(current, next) && !changed(previous, nextPrev))
        {
            return;
        }

        switch (trackId)
        {
            case "yaw" ->
            {
                entity.setYaw((float) next);
                entity.setPrevYaw((float) nextPrev);
            }
            case "pitch" ->
            {
                entity.setPitch((float) next);
                entity.setPrevPitch((float) nextPrev);
            }
            case "headYaw" ->
            {
                entity.setHeadYaw((float) next);
                entity.setPrevHeadYaw((float) nextPrev);
            }
            case "bodyYaw" ->
            {
                entity.setBodyYaw((float) next);
                entity.setPrevBodyYaw((float) nextPrev);
            }
            default ->
            {
            }
        }
    }

    private static double angleOf(IEntity entity, String trackId, boolean previous)
    {
        return switch (trackId)
        {
            case "yaw" -> previous ? entity.getPrevYaw() : entity.getYaw();
            case "pitch" -> previous ? entity.getPrevPitch() : entity.getPitch();
            case "headYaw" -> previous ? entity.getPrevHeadYaw() : entity.getHeadYaw();
            case "bodyYaw" -> previous ? entity.getPrevBodyYaw() : entity.getBodyYaw();
            default -> 0D;
        };
    }

    private static void overlayEntityStick(
        IEntity entity,
        int index,
        String trackId,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack formModifiers,
        ModifierStack contextModifiers
    )
    {
        float[] sticks = entity.getExtraVariables();

        if (sticks == null || index < 0 || index >= sticks.length)
        {
            return;
        }

        double next = fold(trackId, sticks[index], context, maps, tick, formModifiers, contextModifiers);

        if (changed(sticks[index], next))
        {
            sticks[index] = (float) next;
        }
    }
}
