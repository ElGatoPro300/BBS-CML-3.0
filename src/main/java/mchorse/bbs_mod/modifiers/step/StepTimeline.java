package mchorse.bbs_mod.modifiers.step;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierClipBindingEligibility;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierScope;

import java.util.List;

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
     * @param stablePath the stable path of the property, or {@code null} when no Step has such a binding
     * @param bone       the bone of a pose track, or {@code null}
     */
    public static float propertyTime(List<Modifier> stack, Modifier until, ModifierKeyframeContext context, ModifierKeyframeMaps maps, boolean pose, String stablePath, String bone, float tick)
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

                if ((pose ? settings.pose() : settings.properties()) || bindsProperty(step, pose, stablePath, bone))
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

            if (!pose && kind == ModifierReplayBindingKind.FORM_VALUE)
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
