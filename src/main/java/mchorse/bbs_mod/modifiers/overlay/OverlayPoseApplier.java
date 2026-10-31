package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.LimbVariableId;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What an Pose Overlay does at each pose of the walk. The pose of the form (in the Form scope, owner form only) or the bones the
 * Limb scope ticks get, as much as their weight says, the pose track of the form (the "Pose base", a whole pose) and then the track
 * of each bone, both added with {@link OverlayMath} like the overlay tracks of a replay. The values a rule wrote for a bone
 * ({@code limb.<bone>.<channel>}) replace the ones of its track before they are added.
 */
public final class OverlayPoseApplier
{
    private OverlayPoseApplier()
    {
    }

    public static void apply(OverlayPoseModifier overlay, PoseTarget target, ModifierEnv env)
    {
        Pose pose = target.pose();
        ModifierKeyframeMaps maps = env.maps();

        /* The tracks are keys of the host: without them (the form editor, a live entity) there is nothing to add */
        if (pose == null || maps == null)
        {
            return;
        }

        ModifierKeyframeContext context = env.keyContext();
        float tick = env.tick();
        String instanceId = overlay.instanceId.get();

        if (overlay.muted.get() || !ModifierParamResolver.resolveBooleanHost(context, maps, instanceId, "enabled", tick, overlay.enabled.get()))
        {
            return;
        }

        float envelope = Math.min(1F, ModifierParamResolver.resolveFloatHost(context, maps, instanceId, "envelope", tick, overlay.envelope.get()))
            * target.blend();
        float epsilon = ModifierScopeWeights.applyEpsilon();

        if (envelope <= epsilon)
        {
            return;
        }

        /* The Form scope belongs to the owner form only */
        String prefix = target.prefix();
        float formStrength = prefix.isEmpty()
            ? ModifierScopeWeights.resolveForm(context, maps, instanceId, tick, overlay.targetFilter) * envelope
            : 0F;
        float limbStrength = ModifierScopeWeights.resolveLimb(context, maps, instanceId, tick, overlay.targetFilter) * envelope;

        if (formStrength <= epsilon && limbStrength <= epsilon)
        {
            return;
        }

        new Pass(overlay, maps, context, tick, prefix, formStrength, limbStrength).run(pose);
    }

    /** One walk of the overlay over one pose. */
    private static final class Pass
    {
        private final String instanceId;
        private final ModifierKeyframeMaps maps;
        private final ModifierKeyframeContext context;
        private final ModifierKeyframeBank bank;
        private final Set<String> targets;
        private final float tick;
        private final String prefix;
        private final float formStrength;
        private final float limbStrength;
        private final float epsilon = ModifierScopeWeights.applyEpsilon();

        private Pass(OverlayPoseModifier overlay, ModifierKeyframeMaps maps, ModifierKeyframeContext context, float tick, String prefix, float formStrength, float limbStrength)
        {
            this.instanceId = overlay.instanceId.get();
            this.maps = maps;
            this.context = context;
            this.bank = maps.getActiveBank(this.instanceId);
            this.targets = overlay.targetFilter.targets.get();
            this.tick = tick;
            this.prefix = prefix;
            this.formStrength = formStrength;
            this.limbStrength = limbStrength;
        }

        private void run(Pose pose)
        {
            this.base(pose);

            Map<String, List<LimbVariableId>> overridden = this.overridden();

            for (String bone : new ArrayList<>(pose.transforms.keySet()))
            {
                float weight = this.weightOf(this.prefix + LimbTarget.boneId(bone));

                if (weight > this.epsilon)
                {
                    this.bone(pose, bone, weight, overridden.get(bone));
                }
            }
        }

        /** The "Pose base": the whole pose of the form, added to its bones. */
        private void base(Pose pose)
        {
            float weight = this.weightOf(this.prefix + LimbTarget.SELF_SEGMENT);

            if (weight <= this.epsilon)
            {
                return;
            }

            KeyframeChannel<?> channel = OverlayPoseTracks.channelOf(this.maps, this.instanceId, this.bank, this.prefix + LimbTarget.SELF_SEGMENT);
            Object sample = channel == null ? null : channel.interpolate(this.tick);

            if (!(sample instanceof Pose base))
            {
                return;
            }

            for (Map.Entry<String, PoseTransform> entry : base.transforms.entrySet())
            {
                OverlayMath.addBone(pose.get(entry.getKey()), entry.getValue(), weight);
            }
        }

        private void bone(Pose pose, String bone, float weight, List<LimbVariableId> rules)
        {
            KeyframeChannel<?> channel = OverlayPoseTracks.channelOf(this.maps, this.instanceId, this.bank, this.prefix + LimbTarget.boneId(bone));
            Object sample = channel == null ? null : channel.interpolate(this.tick);
            PoseTransform track = sample instanceof PoseTransform keyed ? keyed : null;

            if (track == null && rules == null)
            {
                return;
            }

            if (track == null)
            {
                track = new PoseTransform();
            }

            if (rules != null)
            {
                this.applyRules(rules, track);
            }

            OverlayMath.addBone(pose.get(bone), track, weight);
        }

        /** How much of the overlay a target gets: the Form scope for the owner, plus what the Limb scope ticks (keys and rules included). */
        private float weightOf(String limbPath)
        {
            float weight = this.formStrength;

            if (this.limbStrength > this.epsilon)
            {
                weight += this.limbStrength * ModifierTargetWeights.resolve(this.context, this.maps, this.instanceId, limbPath, this.tick, this.targets);
            }

            return Math.min(1F, weight);
        }

        /** The per-bone values the rules wrote, by bone, for the form this walk is about. */
        private Map<String, List<LimbVariableId>> overridden()
        {
            ModifierOverrides overrides = this.maps.getEvaluationOverrides();

            if (overrides == null || overrides.isEmpty())
            {
                return Map.of();
            }

            Map<String, List<LimbVariableId>> byBone = new HashMap<>();

            for (String id : overrides.ids(this.instanceId, ""))
            {
                LimbVariableId parsed = OverlayPoseVariables.LIMB.parse(id);

                if (parsed != null && !parsed.isSelf() && this.prefix.equals(prefixOf(parsed.chain())))
                {
                    byBone.computeIfAbsent(parsed.bone(), (key) -> new ArrayList<>()).add(parsed);
                }
            }

            return byBone;
        }

        private void applyRules(List<LimbVariableId> rules, PoseTransform track)
        {
            ModifierOverrides overrides = this.maps.getEvaluationOverrides();
            Vector3f euler = track.getEulerRotation(new Vector3f());
            boolean rotated = false;

            for (LimbVariableId rule : rules)
            {
                String param = rule.param();
                int axis = param.charAt(param.length() - 1) - 'x';

                if (param.startsWith("translate"))
                {
                    track.translate.setComponent(axis, (float) overrides.apply(this.instanceId, rule.id(), ValueType.FLOAT, track.translate.get(axis)));
                }
                else if (param.startsWith("scale"))
                {
                    track.scale.setComponent(axis, (float) overrides.apply(this.instanceId, rule.id(), ValueType.FLOAT, track.scale.get(axis)));
                }
                else
                {
                    float degrees = MathUtils.toDeg(euler.get(axis));

                    euler.setComponent(axis, MathUtils.toRad((float) overrides.apply(this.instanceId, rule.id(), ValueType.FLOAT, degrees)));
                    rotated = true;
                }
            }

            if (rotated)
            {
                track.rotate.set(euler);
                track.rotationMode = Transform.RotationMode.EULER;
            }
        }

        private static String prefixOf(List<String> chain)
        {
            String prefix = "";

            for (String uid : chain)
            {
                prefix = LimbTarget.childPrefix(prefix, uid);
            }

            return prefix;
        }
    }
}
