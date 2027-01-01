package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.render.CubicRenderer.PivotFrame;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Entry point for runtime IK application and queries.
 */
public final class ModelIKRuntime
{
    private ModelIKRuntime()
    {
    }

    /** @param placed where the form is, from what the root of its tree hangs from, for the chains that follow a path; {@code null} leaves them out */
    public static void apply(ModelInstance instance, ModelForm form, Map<String, Vector3f> controllerTargets, Map<String, Vector3f> poleTargets, Matrix4f placed)
    {
        if (instance != null)
        {
            apply(instance.model, form, controllerTargets, poleTargets, placed);
        }
    }

    public static void apply(IModel model, ModelForm form, Map<String, Vector3f> controllerTargets, Map<String, Vector3f> poleTargets, Matrix4f placed)
    {
        if (model == null || form == null)
        {
            return;
        }

        DriverApplier.apply(model, form);

        ModelIKCache.Compiled compiled = ModelIKCache.compile(model, form);
        List<ModelIKCache.CompiledChain> chains = compiled == null || compiled.chains() == null ? List.of() : compiled.chains();
        List<SplineIkApplier.Chain> splines = SplineIkApplier.compile(model, form, placed);

        if (chains.isEmpty() && splines.isEmpty())
        {
            return;
        }

        Map<String, IKControl> controls = new HashMap<>();

        for (ModelIKCache.CompiledChain chain : chains)
        {
            FormBone bone = form.bones.getBone(chain.tip());

            controls.put(chain.tip(), bone == null ? IKControl.DEFAULT : bone.ik.get());
        }

        ModelIKApplier.apply(model, chains, compiled == null ? Map.of() : compiled.bones(), controllerTargets, poleTargets, form.ikTargetWeights, form.poleTargetWeights, controls, splines);
        LookApplier.apply(model, chains, controllerTargets, form.ikTargetWeights, controls);
    }

    /** Takes a target to where the scene says it is ({@code ModelForm.ikTargetOverrides}), as much as its weight. */
    static void moveTarget(Map<String, PivotFrame> frames, String bone, Map<String, Vector3f> targets, Map<String, Float> weights)
    {
        PivotFrame frame = frames.get(bone);
        Vector3f target = targets == null ? null : targets.get(bone);

        if (frame != null && target != null)
        {
            Float weight = weights == null ? null : weights.get(bone);

            frames.put(bone, new PivotFrame(new Vector3f(frame.position()).lerp(target, weight == null ? 1F : weight), frame.parentRotation(), frame.worldRotation(), frame.scale()));
        }
    }

    public static boolean isCyclicTarget(IModel model, String tip, int chainLength, String target)
    {
        if (model == null || tip == null || tip.isEmpty() || target == null || target.isEmpty())
        {
            return false;
        }

        return ModelIKCache.chainIdsFor(model, tip, chainLength).contains(target);
    }

    public static boolean isClassicShape(IModel model, String tip, int chainLength, boolean tipRotation)
    {
        if (model == null || tip == null || tip.isEmpty())
        {
            return false;
        }

        List<String> ids = ModelIKCache.chainIdsFor(model, tip, chainLength);
        int size = ids.size();

        if (tipRotation && ModelIKApplier.autoTailId(model, ids) != null)
        {
            size--;
        }

        return size == 3;
    }

    /** Whether a chain is a limb with a joint inside and its end, so the joint can be solved. */
    public static boolean isBendShape(IModel model, String tip, int chainLength)
    {
        if (model == null || tip == null || tip.isEmpty())
        {
            return false;
        }

        return BendLimbApplier.getLimb(model, ModelIKCache.chainIdsFor(model, tip, chainLength)) != null;
    }

    /** Whether a bone is one of the chain or goes with it, so it cannot be what a bone that looks or a curve goes after. */
    public static boolean isCarried(IModel model, String tip, int chainLength, String bone)
    {
        return model != null && model.getAllGroupKeys().contains(tip) && model.getAllGroupKeys().contains(bone)
            && ModelIKCache.isCarried(model, ModelIKCache.chainIdsFor(model, tip, chainLength), bone);
    }

    public static List<String> chainBones(IModel model, String tip, int chainLength)
    {
        if (model == null || tip == null || tip.isEmpty())
        {
            return Collections.emptyList();
        }

        return ModelIKCache.chainIdsFor(model, tip, chainLength);
    }

    public static boolean isRotationConstrained(IModel model, ModelForm form, String bone)
    {
        if (model == null || form == null || bone == null || bone.isEmpty())
        {
            return false;
        }

        ModelIKCache.Compiled compiled = ModelIKCache.compile(model, form);

        if (compiled == null || compiled.chains() == null)
        {
            return false;
        }

        for (ModelIKCache.CompiledChain chain : compiled.chains())
        {
            if (chain == null || chain.chainRootToEffector() == null)
            {
                continue;
            }

            FormBone tipBone = form.bones.getBone(chain.tip());
            IKControl control = tipBone == null ? IKControl.DEFAULT : tipBone.ik.get();

            if (!control.enabled || control.weight <= 0F)
            {
                continue;
            }

            if (!chain.chainRootToEffector().contains(bone))
            {
                continue;
            }

            if (chain.mode() == IKMode.LOOK ? !chain.look().slide() : !bone.equals(chain.tip()) || chain.tipRotation())
            {
                return true;
            }
        }

        return false;
    }

    public static Map<String, List<String>> getChains(IModel model, ModelForm form)
    {
        ModelIKCache.Compiled compiled = ModelIKCache.compile(model, form);

        if (compiled == null || compiled.chains() == null || compiled.chains().isEmpty())
        {
            return Collections.emptyMap();
        }

        Map<String, List<String>> chains = new LinkedHashMap<>();

        for (ModelIKCache.CompiledChain chain : compiled.chains())
        {
            chains.put(chain.tip(), List.copyOf(chain.chainRootToEffector()));
        }

        return chains;
    }

    public static List<String> getControllers(IModel model, ModelForm form)
    {
        return targetsOf(model, form, false);
    }

    public static List<String> getPoleControllers(IModel model, ModelForm form)
    {
        return targetsOf(model, form, true);
    }

    private static List<String> targetsOf(IModel model, ModelForm form, boolean pole)
    {
        if (model == null || form == null)
        {
            return Collections.emptyList();
        }

        ModelIKCache.Compiled compiled = ModelIKCache.compile(model, form);

        if (compiled == null || compiled.chains() == null || compiled.chains().isEmpty())
        {
            return Collections.emptyList();
        }

        Set<String> unique = new LinkedHashSet<>();

        for (ModelIKCache.CompiledChain chain : compiled.chains())
        {
            String target = pole ? chain.poleTarget() : chain.target();

            if (target != null && !target.isEmpty())
            {
                unique.add(target);
            }
        }

        return unique.isEmpty() ? Collections.emptyList() : new ArrayList<>(unique);
    }
}
