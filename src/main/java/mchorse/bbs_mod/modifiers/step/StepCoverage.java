package mchorse.bbs_mod.modifiers.step;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.ModifierClipBindingEligibility;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeOverlayChannels;

import java.util.Set;

/**
 * What a Step Interpolation covers: the groups that are on, its bindings (single properties, bones, channels and clip tracks) and, for what
 * belongs to a bone, the chosen bones of the Limb scope.
 *
 * <p>The scope narrows the groups that act on bones (pose, procedural, physics): with the Form weight on they reach every bone; with only the
 * Limb weight on they reach the chosen ones, or the whole form when it is chosen itself. The other groups and the bindings do not depend on
 * the scope. A Step of the Form scope leaves the body parts of its form alone when it does not include them; a binding on one still counts. A Step
 * of the Clip scope covers clip tracks and nothing else.</p>
 */
final class StepCoverage
{
    private StepCoverage()
    {}

    static boolean covers(StepModifier step, TimeTarget target, ModifierEnv env)
    {
        boolean clip = target.kind() == TimeTarget.Kind.CLIP;

        if (clip != (step.targetFilter.getScope() == ModifierScope.CLIP))
        {
            return false;
        }

        return switch (target.kind())
        {
            case MODIFIER -> includes(step, target) && (step.covers(StepGroups.POSE, env) || step.covers(StepGroups.PROPERTIES, env));
            case PROPERTY -> includes(step, target) && step.covers(StepGroups.PROPERTIES, env) || bindsProperty(step, target);
            case TRANSFORM -> includes(step, target) && step.covers(StepGroups.TRANSFORM, env) || bindsProperty(step, target);
            case POSE -> step.covers(StepGroups.POSE, env) && reaches(step, target, env) || bindsPose(step, target);
            case PROCEDURAL -> step.covers(StepGroups.PROCEDURAL, env) && reaches(step, target, env);
            case PHYSICS -> step.covers(StepGroups.PHYSICS, env) && reaches(step, target, env);
            case TEXTURES -> step.covers(StepGroups.TEXTURES, env);
            case CHANNEL -> StepGroups.MOVEMENT_CHANNELS.contains(target.path()) && step.covers(StepGroups.MOVEMENT, env) || bindsChannel(step, target.path());
            case CLIP -> step.covers(StepGroups.CLIP, env) || bindsClipTrack(step, target);
            case ANY -> coversAny(step, env);
        };
    }

    /** Whether some binding points at a property or at a bone of a pose, which are found by their path. */
    static boolean bindsProperties(StepModifier step)
    {
        for (ModifierReplayBinding binding : step.replayBindings.getAllTyped())
        {
            if (binding.getKind() == ModifierReplayBindingKind.FORM_VALUE || binding.getKind() == ModifierReplayBindingKind.POSE_TRACK)
            {
                return true;
            }
        }

        return false;
    }

    /** Whether it covers something of the form: any group but the one of the clips, or any binding. */
    private static boolean coversAny(StepModifier step, ModifierEnv env)
    {
        for (String group : StepGroups.ALL)
        {
            if (!group.equals(StepGroups.CLIP) && step.covers(group, env))
            {
                return true;
            }
        }

        return !step.replayBindings.getAllTyped().isEmpty();
    }

    /** Whether the form a target belongs to is one the Step acts on: its own, or a body part when the Form scope includes them. */
    private static boolean includes(StepModifier step, TimeTarget target)
    {
        return target.limbs() == null || target.limbs().isEmpty() || step.targetFilter.getScope() != ModifierScope.FORM || step.targetFilter.includeBodyParts.get();
    }

    /** Whether the scope of the Step reaches a bone: the whole form, or the chosen limbs of the Limb scope. */
    private static boolean reaches(StepModifier step, TimeTarget target, ModifierEnv env)
    {
        String id = step.instanceId.get();
        float epsilon = ModifierScopeWeights.applyEpsilon();

        if (ModifierScopeWeights.resolveForm(env.keyContext(), env.maps(), id, env.tick(), step.targetFilter) > epsilon && includes(step, target))
        {
            return true;
        }

        if (target.limbs() == null || ModifierScopeWeights.resolveLimb(env.keyContext(), env.maps(), id, env.tick(), step.targetFilter) <= epsilon)
        {
            return false;
        }

        LimbReach reach = LimbReach.of(step, env, target.limbs(), ModifierScope.LIMB);

        return reach.whole() || target.bone() != null && reach.limbs().contains(LimbTarget.LIMB_SEGMENT + "/" + target.bone());
    }

    private static boolean bindsProperty(StepModifier step, TimeTarget target)
    {
        if (target.path() == null)
        {
            return false;
        }

        for (ModifierReplayBinding binding : step.replayBindings.getAllTyped())
        {
            if (binding.getKind() == ModifierReplayBindingKind.FORM_VALUE && target.path().equals(binding.targetPath.get())
                && selectsComponent(binding.channels.get(), target.path(), target.part()))
            {
                return true;
            }
        }

        return false;
    }

    /** A binding on a pose with no bones chosen covers all of them. */
    private static boolean bindsPose(StepModifier step, TimeTarget target)
    {
        if (target.path() == null)
        {
            return false;
        }

        for (ModifierReplayBinding binding : step.replayBindings.getAllTyped())
        {
            if (binding.getKind() == ModifierReplayBindingKind.POSE_TRACK && target.path().equals(binding.targetPath.get())
                && (binding.bones.get().isEmpty() || target.bone() != null && binding.bones.get().contains(target.bone())))
            {
                return true;
            }
        }

        return false;
    }

    /**
     * Whether the components a binding selects include one: the whole track when {@code componentId} is {@code null}, a component
     * otherwise. A binding that selects everything ({@code *}), the id of the track or nothing selects the whole track and every
     * component; a binding that lists components selects only them (and not the whole track).
     */
    private static boolean selectsComponent(Set<String> channels, String trackId, String componentId)
    {
        if (channels == null || channels.isEmpty() || channels.contains(KeyframeOverlayChannels.SCALAR) || channels.contains(trackId))
        {
            return true;
        }

        return componentId != null && channels.contains(componentId);
    }

    private static boolean bindsChannel(StepModifier step, String channelId)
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

    /** A binding with no clip covers that track in every clip. */
    private static boolean bindsClipTrack(StepModifier step, TimeTarget target)
    {
        for (ModifierReplayBinding binding : step.replayBindings.getAllTyped())
        {
            if (binding.getKind() != ModifierReplayBindingKind.CLIP_NUMERIC_TRACK)
            {
                continue;
            }

            String bound = binding.clipId.get();

            if ((bound == null || bound.isEmpty() || bound.equals(target.path())) && ModifierClipBindingEligibility.matchesTrack(binding.targetPath.get(), target.part()))
            {
                return true;
            }
        }

        return false;
    }
}
