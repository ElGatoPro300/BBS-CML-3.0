package mchorse.bbs_mod.modifiers.step;

import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierClipBindingEligibility;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeOverlayChannels;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The time a modifier or a value is read at when Step Interpolation modifiers are in the stack, in the order of the stack: the
 * modifiers that come after a Step see the stepped time of what the Step covers, the ones before it see the real time. The
 * steps compose (a second Step steps the time the first one gave). Pure data: the walks that loop over a stack ask it for the
 * tick of each modifier.
 *
 * <p>There are three questions, because a Step covers different things in each: the {@code form} time (the pose and the
 * properties of the form, for the modifiers of the Form and Limb scopes), the time of a numeric {@code channel} of the entity
 * (the Movement group and the bindings on that channel) and the time of a {@code clip} track (the clip group and the clip
 * bindings). Passing {@code null} as {@code until} asks for the time of the value itself: every Step of the stack applies.</p>
 */
public final class StepTimeline
{
    private StepTimeline()
    {}

    /** Whether a stack has a Step at all, so a walk can skip the work (and the allocations) when it has none. */
    public static boolean hasStep(List<Modifier> stack)
    {
        if (stack != null)
        {
            for (Modifier modifier : stack)
            {
                if (modifier instanceof StepModifier)
                {
                    return true;
                }
            }
        }

        return false;
    }

    /** The tick the pose and the properties of the form are read at, for the modifiers of the Form and Limb scopes after the Step. */
    public static float formTime(List<Modifier> stack, Modifier until, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        float time = tick;

        for (Modifier modifier : stack)
        {
            if (modifier == until)
            {
                break;
            }

            if (modifier instanceof StepModifier step && step.targetFilter.getScope() != ModifierScope.CLIP && step.isActive(context, maps, time))
            {
                StepSettings settings = step.settings(context, maps, time);

                if (settings.pose() || settings.properties())
                {
                    time = settings.stepped(time);
                }
            }
        }

        return time;
    }

    /**
     * The tick a channel of the properties of the form is read at: the Pose group for a pose (a bone track), the Properties
     * group for the rest, or a binding of the Step on that property (a form value) or on that bone of that pose.
     *
     * <p>The scope of the Step narrows the Pose group: with the Form weight on it reaches every bone; with only the Limb weight
     * on it reaches the chosen bones (or the whole pose when {@code self} is chosen). The Properties group and the bindings
     * do not depend on the scope.</p>
     *
     * @param prefix     the body-part chain of the form the pose belongs to, relative to the owner of the stack ({@code ""}
     *                   for the owner itself), or {@code null} when it is not known (a nested form): a Limb scope then reaches nothing
     * @param stablePath the stable path of the property, or {@code null} when no Step has such a binding
     * @param bone       the bone of a pose track, or {@code null}
     */
    public static float propertyTime(List<Modifier> stack, Modifier until, ModifierKeyframeContext context, ModifierKeyframeMaps maps, boolean pose, String prefix, String stablePath, String bone, float tick)
    {
        float time = tick;

        for (Modifier modifier : stack)
        {
            if (modifier == until)
            {
                break;
            }

            if (modifier instanceof StepModifier step && step.targetFilter.getScope() != ModifierScope.CLIP && step.isActive(context, maps, time))
            {
                StepSettings settings = step.settings(context, maps, time);

                if ((pose ? settings.pose() && reachesPose(step, context, maps, prefix, bone, time) : settings.properties()) || bindsProperty(step, pose, stablePath, bone))
                {
                    time = settings.stepped(time);
                }
            }
        }

        return time;
    }

    /**
     * The chain of body parts the limbs of the Limb scope are written with, for the pose property at a stable path: the
     * persistent ids before the name of the property become {@code bp/<id>/} each ({@code a/b/pose} gives {@code bp/a/bp/b/}),
     * and a property of the form itself gives {@code ""}.
     */
    public static String limbPrefix(String stablePropertyPath)
    {
        if (stablePropertyPath == null)
        {
            return null;
        }

        String[] segments = stablePropertyPath.split("/");
        StringBuilder out = new StringBuilder();

        for (int i = 0; i < segments.length - 1; i++)
        {
            out.append(LimbTarget.BODY_PART_SEGMENT).append('/').append(segments[i]).append('/');
        }

        return out.toString();
    }

    /**
     * The time the whole form shows at a tick: every active Step of the stack that covers something steps it. The copies of a
     * Trail are generated at this time (the instant that moves back by each lag), so they change all at once when the body
     * steps instead of sliding between steps.
     */
    public static float leadTime(List<Modifier> stack, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        return leadTime(stack, null, context, maps, tick);
    }

    /** Same, for the Steps that come before {@code until} only (what a modifier below them reads); {@code null}: all of them. */
    public static float leadTime(List<Modifier> stack, Modifier until, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        float time = tick;

        for (Modifier modifier : stack)
        {
            if (modifier == until)
            {
                break;
            }

            if (modifier instanceof StepModifier step && step.targetFilter.getScope() != ModifierScope.CLIP && step.isActive(context, maps, time))
            {
                StepSettings settings = step.settings(context, maps, time);

                if (settings.movement() || settings.pose() || settings.procedural() || settings.physics() || settings.transform() || settings.properties() || settings.textures() || !step.replayBindings.getAllTyped().isEmpty())
                {
                    time = settings.stepped(time);
                }
            }
        }

        return time;
    }

    /**
     * The most the stepped time of {@link #leadTime} can be behind the real one: the sum of the steps of the active Steps that
     * cover something. The copies of a Trail start from the stepped time, so what they read (the history of the positions, the
     * baked poses) has to reach back that far more than the longest lag; a history that is too short makes a copy read nothing
     * and be solved the ordinary way, which runs the animators with its own time.
     */
    public static float leadLag(List<Modifier> stack, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        return leadLag(stack, null, context, maps, tick);
    }

    /** Same, for the Steps that come before {@code until} only; {@code null}: all of them. */
    public static float leadLag(List<Modifier> stack, Modifier until, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        float lag = 0F;

        for (Modifier modifier : stack)
        {
            if (modifier == until)
            {
                break;
            }

            if (modifier instanceof StepModifier step && step.targetFilter.getScope() != ModifierScope.CLIP && step.isActive(context, maps, tick))
            {
                StepSettings settings = step.settings(context, maps, tick);

                if (settings.movement() || settings.pose() || settings.procedural() || settings.physics() || settings.transform() || settings.properties() || settings.textures() || !step.replayBindings.getAllTyped().isEmpty())
                {
                    lag += Math.max(1F, settings.step()) + Math.abs(settings.offset());
                }
            }
        }

        return lag;
    }

    /** Whether the scope of the Step reaches a bone of a pose: the whole form, or the chosen limbs of the Limb scope. */
    private static boolean reachesPose(StepModifier step, ModifierKeyframeContext context, ModifierKeyframeMaps maps, String prefix, String bone, float time)
    {
        String id = step.instanceId.get();
        float epsilon = ModifierScopeWeights.applyEpsilon();

        if (ModifierScopeWeights.resolveForm(context, maps, id, time, step.targetFilter) > epsilon)
        {
            return true;
        }

        if (prefix == null || ModifierScopeWeights.resolveLimb(context, maps, id, time, step.targetFilter) <= epsilon)
        {
            return false;
        }

        LimbReach reach = LimbReach.of(step, new ModifierEnv(time, context, maps, InstanceContext.ROOT), prefix, ModifierScope.LIMB);

        return reach.whole() || (bone != null && reach.limbs().contains(LimbTarget.LIMB_SEGMENT + "/" + bone));
    }

    /** Whether any active Step of the stack steps the procedural animation of the form (the Procedural group in the scope that reaches it). */
    public static boolean proceduralCovered(List<Modifier> stack, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        for (Modifier modifier : stack)
        {
            if (modifier instanceof StepModifier step && step.targetFilter.getScope() != ModifierScope.CLIP && step.isActive(context, maps, tick))
            {
                StepSettings settings = step.settings(context, maps, tick);

                if (settings.procedural() && reachesPose(step, context, maps, "", null, tick))
                {
                    return true;
                }
            }
        }

        return false;
    }

    /**
     * The tick the procedural animation of a form (the age the animators read, the swing of the limbs, the physics of a bone) is
     * read at: stepped by the Procedural group of the Steps before {@code until}.
     */
    public static float proceduralTime(List<Modifier> stack, Modifier until, ModifierKeyframeContext context, ModifierKeyframeMaps maps, String prefix, String bone, float tick)
    {
        float time = tick;

        for (Modifier modifier : stack)
        {
            if (modifier == until)
            {
                break;
            }

            if (modifier instanceof StepModifier step && step.targetFilter.getScope() != ModifierScope.CLIP && step.isActive(context, maps, time))
            {
                StepSettings settings = step.settings(context, maps, time);

                if (settings.procedural() && reachesPose(step, context, maps, prefix, bone, time))
                {
                    time = settings.stepped(time);
                }
            }
        }

        return time;
    }

    /**
     * The time the whole form shows its procedural animation at, and the bones the Procedural group steps at another time (the Limb scope of a
     * Step reaches some bones only): the bones are grouped by that time, in the order they were given. A form whose bones all show the same
     * time has no groups.
     *
     * @param formTime the time of the whole form ({@link #proceduralTime} with no bone)
     * @param bones    time to the bones (names, not limb ids) shown at it, only those that differ from {@code formTime}
     */
    public record ProceduralSplit(float formTime, Map<Float, Set<String>> bones)
    {
        /** @return whether every bone shows the animation at the time of the whole form */
        public boolean isUniform()
        {
            return this.bones.isEmpty();
        }
    }

    /**
     * Splits the procedural animation of the owner form by the bones a Step reaches on its own: for a mob, which draws its bones from one set of
     * values of the entity, each group needs its own set (see the mob limb plan, M6).
     *
     * @param bones the names of the bones of the form
     */
    public static ProceduralSplit proceduralSplit(List<Modifier> stack, ModifierKeyframeContext context, ModifierKeyframeMaps maps, Collection<String> bones, float tick)
    {
        float formTime = proceduralTime(stack, null, context, maps, "", null, tick);
        Map<Float, Set<String>> groups = new LinkedHashMap<>();

        for (String bone : bones)
        {
            float time = proceduralTime(stack, null, context, maps, "", bone, tick);

            if (time != formTime)
            {
                groups.computeIfAbsent(time, (key) -> new LinkedHashSet<>()).add(bone);
            }
        }

        return new ProceduralSplit(formTime, groups);
    }

    /**
     * The tick the physics of the chain that starts at a bone is read at: stepped by the Physics group of the Steps of the stack
     * (the Limb scope reaches the chain when it chose its first bone).
     */
    public static float physicsTime(List<Modifier> stack, ModifierKeyframeContext context, ModifierKeyframeMaps maps, String prefix, String bone, float tick)
    {
        float time = tick;

        for (Modifier modifier : stack)
        {
            if (modifier instanceof StepModifier step && step.targetFilter.getScope() != ModifierScope.CLIP && step.isActive(context, maps, time))
            {
                StepSettings settings = step.settings(context, maps, time);

                if (settings.physics() && reachesPose(step, context, maps, prefix, bone, time))
                {
                    time = settings.stepped(time);
                }
            }
        }

        return time;
    }

    /** Whether a channel of the properties of a form is a transform track of the form (not a bone of a pose). */
    public static boolean isTransformChannel(KeyframeChannel<?> channel)
    {
        return channel.getFactory() == KeyframeFactories.TRANSFORM && !PerLimbService.isPoseBoneChannel(channel.getId());
    }

    /** The tick a transform track of the form is read at: the Transform group, or a binding on that property. */
    public static float transformTime(List<Modifier> stack, ModifierKeyframeContext context, ModifierKeyframeMaps maps, String stablePath, float tick)
    {
        float time = tick;

        for (Modifier modifier : stack)
        {
            if (modifier instanceof StepModifier step && step.targetFilter.getScope() != ModifierScope.CLIP && step.isActive(context, maps, time))
            {
                StepSettings settings = step.settings(context, maps, time);

                if (settings.transform() || bindsProperty(step, false, stablePath, null))
                {
                    time = settings.stepped(time);
                }
            }
        }

        return time;
    }

    /** Whether any active Step of the stack steps the animated textures at a tick. */
    public static boolean texturesCovered(List<Modifier> stack, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        for (Modifier modifier : stack)
        {
            if (modifier instanceof StepModifier step && step.targetFilter.getScope() != ModifierScope.CLIP && step.isActive(context, maps, tick)
                && step.settings(context, maps, tick).textures())
            {
                return true;
            }
        }

        return false;
    }

    /** The tick the frame of the animated textures is read at: stepped by the Textures group of the Steps of the stack. */
    public static float textureTime(List<Modifier> stack, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        float time = tick;

        for (Modifier modifier : stack)
        {
            if (modifier instanceof StepModifier step && step.targetFilter.getScope() != ModifierScope.CLIP && step.isActive(context, maps, time))
            {
                StepSettings settings = step.settings(context, maps, time);

                if (settings.textures())
                {
                    time = settings.stepped(time);
                }
            }
        }

        return time;
    }

    /** Whether any active Step of the stack steps a channel of the entity at a tick. */
    public static boolean channelCovered(List<Modifier> stack, ModifierKeyframeContext context, ModifierKeyframeMaps maps, String channelId, float tick)
    {
        for (Modifier modifier : stack)
        {
            if (modifier instanceof StepModifier step && step.targetFilter.getScope() != ModifierScope.CLIP && step.isActive(context, maps, tick))
            {
                StepSettings settings = step.settings(context, maps, tick);

                if ((settings.movement() && StepGroups.MOVEMENT_CHANNELS.contains(channelId)) || bindsChannel(step, channelId))
                {
                    return true;
                }
            }
        }

        return false;
    }

    /**
     * The tick one component of a form property that holds several numbers (a shape key) is read at: the Properties group and a
     * binding on the whole property step it, and so does a binding that selects that component.
     */
    public static float propertyComponentTime(List<Modifier> stack, ModifierKeyframeContext context, ModifierKeyframeMaps maps, String stablePath, String componentId, float tick)
    {
        return propertyComponentTime(stack, context, maps, stablePath, componentId, false, tick);
    }

    /** Same; {@code transform} says the property is a transform track, which the Transform group steps instead of the Properties group. */
    public static float propertyComponentTime(List<Modifier> stack, ModifierKeyframeContext context, ModifierKeyframeMaps maps, String stablePath, String componentId, boolean transform, float tick)
    {
        float time = tick;

        for (Modifier modifier : stack)
        {
            if (modifier instanceof StepModifier step && step.targetFilter.getScope() != ModifierScope.CLIP && step.isActive(context, maps, time))
            {
                StepSettings settings = step.settings(context, maps, time);

                if ((transform ? settings.transform() : settings.properties()) || bindsProperty(step, false, stablePath, null, componentId))
                {
                    time = settings.stepped(time);
                }
            }
        }

        return time;
    }

    /** Whether any Step of the stack has a binding on a property of the form (so the walk needs the stable paths). */
    public static boolean hasPropertyBinding(List<Modifier> stack)
    {
        for (Modifier modifier : stack)
        {
            if (modifier instanceof StepModifier step)
            {
                for (ModifierReplayBinding binding : step.replayBindings.getAllTyped())
                {
                    if (binding.getKind() == ModifierReplayBindingKind.FORM_VALUE || binding.getKind() == ModifierReplayBindingKind.POSE_TRACK)
                    {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    /** Whether a binding of the Step points at a property of the form, or at a bone of a pose. */
    public static boolean bindsProperty(StepModifier step, boolean pose, String stablePath, String bone)
    {
        return bindsProperty(step, pose, stablePath, bone, null);
    }

    /** Same, for the whole property ({@code componentId} {@code null}) or for one component of it. */
    public static boolean bindsProperty(StepModifier step, boolean pose, String stablePath, String bone, String componentId)
    {
        if (stablePath == null)
        {
            return false;
        }

        for (ModifierReplayBinding binding : step.replayBindings.getAllTyped())
        {
            ModifierReplayBindingKind kind = binding.getKind();

            if (!stablePath.equals(binding.targetPath.get()))
            {
                continue;
            }

            if (!pose && kind == ModifierReplayBindingKind.FORM_VALUE && selectsComponent(binding.channels.get(), stablePath, componentId))
            {
                return true;
            }

            if (pose && kind == ModifierReplayBindingKind.POSE_TRACK && (binding.bones.get().isEmpty() || (bone != null && binding.bones.get().contains(bone))))
            {
                return true;
            }
        }

        return false;
    }

    /** The tick a numeric channel of the entity ({@code bodyYaw}, {@code x}...) is read at. */
    public static float channelTime(List<Modifier> stack, Modifier until, ModifierKeyframeContext context, ModifierKeyframeMaps maps, String channelId, float tick)
    {
        float time = tick;

        for (Modifier modifier : stack)
        {
            if (modifier == until)
            {
                break;
            }

            if (modifier instanceof StepModifier step && step.targetFilter.getScope() != ModifierScope.CLIP && step.isActive(context, maps, time))
            {
                StepSettings settings = step.settings(context, maps, time);

                if ((settings.movement() && StepGroups.MOVEMENT_CHANNELS.contains(channelId)) || bindsChannel(step, channelId))
                {
                    time = settings.stepped(time);
                }
            }
        }

        return time;
    }

    /** The tick a numeric track of a clip is read at; {@code clipUid} may be empty when the clip is not known. */
    public static float clipTime(List<Modifier> stack, Modifier until, ModifierKeyframeContext context, ModifierKeyframeMaps maps, String clipUid, String trackId, float tick)
    {
        float time = tick;

        for (Modifier modifier : stack)
        {
            if (modifier == until)
            {
                break;
            }

            if (modifier instanceof StepModifier step && step.targetFilter.getScope() == ModifierScope.CLIP && step.isActive(context, maps, time))
            {
                StepSettings settings = step.settings(context, maps, time);

                if (settings.clip() || bindsClipTrack(step, clipUid, trackId))
                {
                    time = settings.stepped(time);
                }
            }
        }

        return time;
    }

    /**
     * Whether the components a binding selects include one: the whole track when {@code componentId} is {@code null}, a component
     * otherwise. A binding that selects everything ({@code *}), the id of the track or nothing selects the whole track and every
     * component; a binding that lists components selects only them (and not the whole track).
     */
    static boolean selectsComponent(Set<String> channels, String trackId, String componentId)
    {
        if (channels == null || channels.isEmpty() || channels.contains(KeyframeOverlayChannels.SCALAR) || (trackId != null && channels.contains(trackId)))
        {
            return true;
        }

        return componentId != null && channels.contains(componentId);
    }

    /** Whether a binding of the Step points at a channel of the entity. */
    public static boolean bindsChannel(StepModifier step, String channelId)
    {
        for (ModifierReplayBinding binding : step.replayBindings.getAllTyped())
        {
            if (binding.getKind() == ModifierReplayBindingKind.NUMERIC_TRACK && channelId != null && channelId.equals(binding.targetPath.get()))
            {
                return true;
            }
        }

        return false;
    }

    /** Whether a binding of the Step points at a track of a clip. */
    public static boolean bindsClipTrack(StepModifier step, String clipUid, String trackId)
    {
        for (ModifierReplayBinding binding : step.replayBindings.getAllTyped())
        {
            if (binding.getKind() != ModifierReplayBindingKind.CLIP_NUMERIC_TRACK)
            {
                continue;
            }

            String bound = binding.clipId.get();

            if ((bound == null || bound.isEmpty() || bound.equals(clipUid)) && ModifierClipBindingEligibility.matchesTrack(binding.targetPath.get(), trackId))
            {
                return true;
            }
        }

        return false;
    }
}
