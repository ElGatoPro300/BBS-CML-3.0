package mchorse.bbs_mod.ui.forms.editors.panels.widgets;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ik.BoneDriver;
import mchorse.bbs_mod.cubic.ik.IKControl;
import mchorse.bbs_mod.cubic.ik.IKMode;
import mchorse.bbs_mod.cubic.ik.ModelIKRuntime;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure helper for IK bone tree status markers and classic-solver fallback inspection.
 */
public final class ModelIKBoneMarkers
{
    private static final int MARKER_CHAIN = Colors.A100 | Colors.YELLOW;
    private static final int MARKER_TARGET = Colors.A100 | Colors.CYAN;
    private static final int MARKER_POLE = Colors.A100 | Colors.MAGENTA;
    private static final int MARKER_JOINT = Colors.A100 | Colors.ORANGE;
    private static final int MARKER_CONTROLLER = Colors.A100 | Colors.GREEN;
    private static final int MARKER_OFF = Colors.GRAY;

    public static void compute(IModel model, ModelForm form, Map<String, UIBoneTreeList.Marker[]> out)
    {
        out.clear();

        if (model == null || form == null)
        {
            return;
        }

        Set<String> touched = new HashSet<>();
        Set<String> driven = new HashSet<>();
        Set<String> targets = new HashSet<>();
        Set<String> poles = new HashSet<>();
        Set<String> offControllers = new HashSet<>();

        for (BaseValue value : form.bones.getAll())
        {
            if (!(value instanceof FormBone bone))
            {
                continue;
            }

            String tip = bone.getId();

            if (bone.hasChain())
            {
                IKControl control = bone.ik.get();
                touched.add(tip);

                if (control.enabled)
                {
                    driven.addAll(ModelIKRuntime.chainBones(model, tip, bone.getChainLength()));
                    targets.add(bone.ikTarget.get());

                    if (bone.getMode() == IKMode.CURVE)
                    {
                        targets.addAll(bone.ikPoints.get());
                    }

                    if (control.pole && !bone.ikPoleTarget.get().isEmpty())
                    {
                        poles.add(bone.ikPoleTarget.get());
                    }
                }
                else
                {
                    offControllers.add(bone.ikTarget.get());
                }
            }

            if (!bone.joint.get().isFree())
            {
                touched.add(tip);
            }

            if (bone.boneController.get() && model.getAllGroupKeys().contains(tip))
            {
                touched.add(tip);
            }

            for (BoneDriver driver : bone.drivers.get())
            {
                targets.add(driver.control());
                driven.add(tip);
            }
        }

        touched.addAll(driven);
        touched.addAll(targets);
        touched.addAll(poles);
        touched.addAll(offControllers);

        for (String name : touched)
        {
            FormBone bone = form.bones.getBone(name);
            boolean hasChain = bone != null && bone.hasChain();
            UIBoneTreeList.Marker slotChain = null;
            UIBoneTreeList.Marker slotController = null;
            UIBoneTreeList.Marker slotJoint = null;

            if (hasChain)
            {
                slotChain = new UIBoneTreeList.Marker(bone.ik.get().enabled ? MARKER_CHAIN : MARKER_OFF, false);
            }
            else if (driven.contains(name))
            {
                slotChain = new UIBoneTreeList.Marker(MARKER_CHAIN, true);
            }

            if (targets.contains(name))
            {
                slotController = new UIBoneTreeList.Marker(MARKER_TARGET, false);
            }
            else if (poles.contains(name))
            {
                slotController = new UIBoneTreeList.Marker(MARKER_POLE, false);
            }
            else if (bone != null && bone.boneController.get())
            {
                slotController = new UIBoneTreeList.Marker(MARKER_CONTROLLER, false);
            }
            else if (offControllers.contains(name))
            {
                slotController = new UIBoneTreeList.Marker(MARKER_OFF, true);
            }

            if (bone != null && !bone.joint.get().isFree())
            {
                slotJoint = new UIBoneTreeList.Marker(MARKER_JOINT, false);
            }

            out.put(name, new UIBoneTreeList.Marker[] {slotChain, slotController, slotJoint});
        }
    }

    public static boolean classicFallsBack(IModel model, ModelForm form, String selectedBone, FormBone formBone)
    {
        if (model == null || form == null || formBone == null)
        {
            return false;
        }

        if (!ModelIKRuntime.isClassicShape(model, selectedBone, formBone.getChainLength(), formBone.ikTipRotation.get()))
        {
            return true;
        }

        return sharesBones(model, form, selectedBone, formBone);
    }

    /** Whether the joint inside the limb cannot be solved: the chain is not a limb with a joint and its end, or another one takes its bones. */
    public static boolean bendFallsBack(IModel model, ModelForm form, String selectedBone, FormBone formBone)
    {
        if (model == null || form == null || formBone == null)
        {
            return false;
        }

        return !ModelIKRuntime.isBendShape(model, selectedBone, formBone.getChainLength()) || sharesBones(model, form, selectedBone, formBone);
    }

    /** Whether the chain cannot follow its curve: another one, or the physics, takes some of its bones. */
    public static boolean curveFallsBack(IModel model, ModelForm form, String selectedBone, FormBone formBone)
    {
        if (model == null || form == null || formBone == null)
        {
            return false;
        }

        List<String> mine = ModelIKRuntime.chainBones(model, selectedBone, formBone.getChainLength());

        for (BaseValue value : form.bones.getAll())
        {
            if (value instanceof FormBone other && !other.physicsEnd.get().isEmpty() && other.physics.get().enabled && model.getAllGroupKeys().contains(other.physicsEnd.get()))
            {
                /* The bones between the two ends of the chain of the physics */
                for (String bone : model.getHierarchyGroups(other.physicsEnd.get()))
                {
                    if (mine.contains(bone))
                    {
                        return true;
                    }

                    if (bone.equals(other.getId()))
                    {
                        break;
                    }
                }
            }
        }

        return sharesBones(model, form, selectedBone, formBone);
    }

    private static boolean sharesBones(IModel model, ModelForm form, String selectedBone, FormBone formBone)
    {
        List<String> mine = ModelIKRuntime.chainBones(model, selectedBone, formBone.getChainLength());

        for (BaseValue value : form.bones.getAll())
        {
            if (!(value instanceof FormBone other) || other.getId().equals(selectedBone))
            {
                continue;
            }

            if (!other.hasChain() || !other.ik.get().enabled || other.getMode() == IKMode.LOOK)
            {
                continue;
            }

            for (String bone : ModelIKRuntime.chainBones(model, other.getId(), other.getChainLength()))
            {
                if (mine.contains(bone))
                {
                    return true;
                }
            }
        }

        return false;
    }

    private ModelIKBoneMarkers()
    {}
}
