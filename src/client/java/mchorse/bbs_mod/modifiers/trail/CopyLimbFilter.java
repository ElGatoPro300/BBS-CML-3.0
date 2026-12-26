package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Scope Limbs for the copies of a Trail or an Array: finds out what they show of every form of the actor ({@link CopyReach}), and hides the rest of the bones of its models. The poses
 * of the forms are edited in place for the draw (the bones that are left out hidden, the others tinted with their weight as opacity); {@link #restore()} puts everything back. The other
 * forms are left out by their renderers.
 */
public final class CopyLimbFilter
{
    static final CopyReach.Bones BONES = new CopyReach.Bones()
    {
        @Override
        public Map<String, String> of(Form form)
        {
            return bonesOf(form);
        }

        @Override
        public String above(Form form, String bone)
        {
            return aboveOf(form, bone);
        }

        @Override
        public boolean fades(Form form)
        {
            return form instanceof ModelForm;
        }
    };

    private final List<Runnable> restore = new ArrayList<>();

    /**
     * @param root the form of the actor
     * @return what the copies of a generator of a source show at a tick, or {@code null} for everything (the scope is not Limbs)
     */
    public static CopyReach reach(CopySource source, CopyGenerator generator, Form root, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        if (generator.scope(context, maps, tick) != ModifierScope.LIMB)
        {
            return source.isRoot() ? null
                : new CopyReach(root, Map.of(source.prefix() + LimbTarget.SELF_SEGMENT, 1F), BONES, generator.copiesBodyParts(context, maps, tick) ? null : source.form());
        }

        Map<String, Float> chosen = new HashMap<>();
        Map<String, Float> limbs = generator.limbs(context, maps, tick);

        /* The limbs of a generator are told from the form it is in */
        (generator.takesLimbsWhole() ? CopyReach.whole(source.form(), limbs, BONES) : limbs).forEach((limb, weight) -> chosen.put(source.prefix() + limb, weight));

        return new CopyReach(root, chosen, BONES);
    }

    private static String aboveOf(Form form, String bone)
    {
        if (form instanceof MobForm)
        {
            return FormUtilsClient.getRenderer(form) instanceof MobFormRenderer renderer ? renderer.getParentBone(bone) : null;
        }

        ModelInstance instance = form instanceof ModelForm model ? ModelFormRenderer.getModel(model) : null;
        RigBone at = instance == null || instance.model == null ? null : instance.model.getBone(bone);

        return at == null || at.getParentBone() == null ? null : at.getParentBone().getBoneName();
    }

    private static Map<String, String> bonesOf(Form form)
    {
        if (!(form instanceof ModelForm || form instanceof MobForm))
        {
            return Map.of();
        }

        Map<String, String> bones = new LinkedHashMap<>();

        for (String bone : FormUtilsClient.getBones(form))
        {
            bones.put(bone, bone);
        }

        ModelInstance instance = form instanceof ModelForm model ? ModelFormRenderer.getModel(model) : null;

        if (instance != null && instance.model != null)
        {
            inherit(instance.model, bones);
        }

        return bones;
    }

    /** The bones that are not in the list of the form (the ones a model hides from it, as the parts of a limb) follow the bone they hang from: nobody could choose them. */
    private static void inherit(IModel model, Map<String, String> bones)
    {
        for (String bone : model.getGroupKeysInHierarchyOrder())
        {
            RigBone above = bones.containsKey(bone) ? null : model.getBone(bone);

            while (above != null && !bones.containsKey(above.getBoneName()))
            {
                above = above.getParentBone();
            }

            bones.putIfAbsent(bone, above == null ? "" : bones.get(above.getBoneName()));
        }
    }

    /** @param reach {@link #reach} */
    public static CopyLimbFilter apply(CopyReach reach)
    {
        CopyLimbFilter filter = new CopyLimbFilter();

        if (reach != null)
        {
            reach.forms().forEach((form, shown) ->
            {
                Map<String, Float> weights = form instanceof ModelForm ? shown.weights() : null;

                if (weights != null)
                {
                    filter.hide(((ModelForm) form).pose.get(), weights);
                }
            });
        }

        return filter;
    }

    private CopyLimbFilter()
    {}

    private void hide(Pose pose, Map<String, Float> weights)
    {
        weights.forEach((bone, weight) ->
        {
            if (bone.equals(PieceReach.FORM))
            {
                return;
            }

            PoseTransform there = pose.transforms.get(bone);
            PoseTransform transform = there == null ? new PoseTransform() : there;

            if (there == null)
            {
                pose.transforms.put(bone, transform);
                this.restore.add(() -> pose.transforms.remove(bone));
            }
            else
            {
                boolean visible = transform.visible;
                float alpha = transform.color.a;

                this.restore.add(() ->
                {
                    transform.visible = visible;
                    transform.color.a = alpha;
                });
            }

            transform.visible = weight > CopyReach.HIDDEN && transform.visible;
            transform.color.a *= weight;
        });
    }

    public void restore()
    {
        this.restore.forEach(Runnable::run);
        this.restore.clear();
    }
}
