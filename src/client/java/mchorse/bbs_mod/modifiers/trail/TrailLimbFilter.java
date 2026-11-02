package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Scope Limbs for a Trail copy: the copy shows only the selected bones of a
 * model form. The pose of the form is edited in place for the draw (unselected
 * bones hidden, the others tinted with their weight as opacity);
 * {@link #restore()} puts every touched transform back. Owner-level bones only
 * ({@code limb/<bone>}); other forms are not filtered.
 */
public final class TrailLimbFilter
{
    private static final TrailLimbFilter NONE = new TrailLimbFilter(null, new HashMap<>(), new ArrayList<>());

    private final Pose pose;
    private final Map<String, float[]> previous;
    private final List<String> created;

    private TrailLimbFilter(Pose pose, Map<String, float[]> previous, List<String> created)
    {
        this.pose = pose;
        this.previous = previous;
        this.created = created;
    }

    public static TrailLimbFilter apply(
        CopyGenerator generator,
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        if (generator.modifier().targetFilter.getScope() != ModifierScope.LIMB || !(form instanceof ModelForm model))
        {
            return NONE;
        }

        Pose pose = model.pose.get();
        TrailLimbFilter filter = new TrailLimbFilter(pose, new HashMap<>(), new ArrayList<>());

        for (String bone : FormUtilsClient.getBones(form))
        {
            float weight = ModifierTargetWeights.resolve(
                context, maps, generator.modifier().instanceId.get(), LimbTarget.boneId(bone), tick, generator.modifier().targetFilter.targets.get()
            );
            PoseTransform transform = pose.transforms.get(bone);

            if (transform == null)
            {
                transform = new PoseTransform();
                pose.transforms.put(bone, transform);
                filter.created.add(bone);
            }
            else
            {
                filter.previous.put(bone, new float[] {transform.visible ? 1F : 0F, transform.color.a});
            }

            transform.visible = weight > 0.001F && transform.visible;
            transform.color.a *= weight;
        }

        return filter;
    }

    /**
     * Bone weights of the Trail's Limbs scope for a model form, or {@code null}
     * when the scope is not Limbs or the form is not a model.
     */
    public static Map<String, Float> weights(
        CopyGenerator generator,
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        if (generator.modifier().targetFilter.getScope() != ModifierScope.LIMB || !(form instanceof ModelForm || form instanceof MobForm))
        {
            return null;
        }

        Map<String, Float> weights = new HashMap<>();

        for (String bone : FormUtilsClient.getBones(form))
        {
            weights.put(bone, ModifierTargetWeights.resolve(
                context, maps, generator.modifier().instanceId.get(), LimbTarget.boneId(bone), tick, generator.modifier().targetFilter.targets.get()
            ));
        }

        return weights;
    }

    /**
     * @param weights the weights of the bones of a mob form ({@link #weights})
     * @return the bones a copy of a mob shows (a weight above zero; a mob has no opacity per bone), or {@code null} for all of them
     */
    public static Set<String> reached(Map<String, Float> weights)
    {
        if (weights == null)
        {
            return null;
        }

        Set<String> bones = new HashSet<>();

        for (Map.Entry<String, Float> entry : weights.entrySet())
        {
            if (entry.getValue() > 0.001F)
            {
                bones.add(entry.getKey());
            }
        }

        return bones;
    }

    public void restore()
    {
        if (this.pose == null)
        {
            return;
        }

        for (String bone : this.created)
        {
            this.pose.transforms.remove(bone);
        }

        for (Map.Entry<String, float[]> entry : this.previous.entrySet())
        {
            PoseTransform transform = this.pose.transforms.get(entry.getKey());

            if (transform != null)
            {
                transform.visible = entry.getValue()[0] != 0F;
                transform.color.a = entry.getValue()[1];
            }
        }
    }
}
