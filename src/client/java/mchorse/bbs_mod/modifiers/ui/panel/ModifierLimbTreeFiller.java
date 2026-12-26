package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.TreeGuides;
import mchorse.bbs_mod.ui.utils.bones.MobBoneTree;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Fills the modifier Limb bone list for one node of the owner form tree: the
 * node's {@code self} pseudo-bone, its model bones, and the targets that no
 * longer resolve anywhere in the tree (red "not found" rows).
 */
public final class ModifierLimbTreeFiller
{
    private ModifierLimbTreeFiller()
    {
    }

    /**
     * @param nodeForm form of the selected tree node, or {@code null} when there is none
     * @param prefix   body-part chain from the owner form to {@code nodeForm}
     * @param targets  every target id stored on the modifier
     * @param resolved every id that resolves in the owner tree ({@link #resolveTree})
     */
    public static void fillNode(
        UIBoneTreeList list,
        Form nodeForm,
        String prefix,
        Set<String> targets,
        Set<String> resolved
    )
    {
        fillNode(list, nodeForm, prefix, targets, resolved, false);
    }

    /**
     * @param showHidden whether the bones the form hides in its configuration are listed too (they stay selected when
     *                   they are not)
     */
    public static void fillNode(
        UIBoneTreeList list,
        Form nodeForm,
        String prefix,
        Set<String> targets,
        Set<String> resolved,
        boolean showHidden
    )
    {
        fillNode(list, nodeForm, prefix, targets, resolved, showHidden, true);
    }

    /**
     * @param listBones whether the bones of the form are listed under its {@code self} row; a modifier that only reaches the base
     *                  transforms of the forms and the body parts lists the {@code self} row alone
     */
    public static void fillNode(
        UIBoneTreeList list,
        Form nodeForm,
        String prefix,
        Set<String> targets,
        Set<String> resolved,
        boolean showHidden,
        boolean listBones
    )
    {
        fillNode(list, nodeForm, prefix, targets, resolved, showHidden, listBones, UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_SELF);
    }

    /**
     * @param selfLabel the name of the first row, the base of the form (a type whose targets are tracks calls it its own way)
     */
    public static void fillNode(
        UIBoneTreeList list,
        Form nodeForm,
        String prefix,
        Set<String> targets,
        Set<String> resolved,
        boolean showHidden,
        boolean listBones,
        IKey selfLabel
    )
    {
        list.beginCustomFill();

        Set<String> shown = new HashSet<>();

        if (nodeForm != null)
        {
            String selfId = prefix + LimbTarget.SELF_SEGMENT;

            list.addCustomRow(selfId, selfLabel.get(), 0, 0, false);
            shown.add(selfId);

            ModelInstance instance = listBones ? modelOf(nodeForm) : null;

            if (instance != null)
            {
                Collection<String> hidden = instance.getEffectiveDisabledBones();
                Predicate<String> hide = showHidden || hidden == null || hidden.isEmpty() ? null : hidden::contains;

                emitBones(list, instance.model, instance.model.getRootGroupKeys(), prefix, 0, 0, hide, shown);
            }
            else if (listBones)
            {
                MobBoneTree.fill(list, mobBonesOf(nodeForm), (bone) -> prefix + LimbTarget.boneId(bone), shown);
            }
        }

        Set<String> orphans = new HashSet<>();

        for (String target : targets)
        {
            if (!resolved.contains(target))
            {
                orphans.add(target);
            }
        }

        List<String> orphanRows = new ArrayList<>(orphans);

        orphanRows.sort(String::compareToIgnoreCase);

        for (int i = 0; i < orphanRows.size(); i++)
        {
            String id = orphanRows.get(i);

            list.addCustomRow(id, id, 0, 0, i == orphanRows.size() - 1);
            shown.add(id);
        }

        list.orphans(orphans, (id) -> UIKeys.FORMS_EDITORS_MODIFIERS_NOT_FOUND);
        list.finishCustomFill();

        List<String> checked = new ArrayList<>();

        for (String target : targets)
        {
            if (shown.contains(target))
            {
                checked.add(target);
            }
        }

        list.setCurrent(checked);
    }

    /**
     * Every target id that currently resolves below {@code owner}: the
     * {@code self} and model bones of each form of the tree.
     */
    public static Set<String> resolveTree(Form owner)
    {
        Set<String> resolved = new HashSet<>();

        if (owner != null)
        {
            collectResolved(owner, "", resolved);
        }

        return resolved;
    }

    public static Set<String> visibleTargetIds(UIBoneTreeList list)
    {
        return new HashSet<>(list.getList());
    }

    /**
     * Replaces targets that belong to the current view; keeps selections from
     * other views.
     */
    public static Set<String> mergeTargets(Set<String> existing, Set<String> visible, List<String> selected)
    {
        Set<String> next = new HashSet<>();

        if (existing != null)
        {
            next.addAll(existing);
        }

        if (visible != null)
        {
            next.removeAll(visible);
        }

        if (selected != null)
        {
            for (String id : selected)
            {
                if (id != null && !id.isEmpty())
                {
                    next.add(id);
                }
            }
        }

        return next;
    }

    public static ModelInstance modelOf(Form form)
    {
        if (!(form instanceof ModelForm modelForm))
        {
            return null;
        }

        ModelInstance instance = ModelFormRenderer.getModel(modelForm);

        return instance != null && instance.model != null ? instance : null;
    }

    /**
     * Whether a bone of a form draws something: cubes or meshes, or for a BOBJ model, weights on the mesh.
     *
     * @param bone its target id, without the body parts in front
     */
    public static boolean hasGeometry(Form form, String bone)
    {
        ModelInstance instance = form == null ? null : modelOf(form);

        if (instance != null && instance.model instanceof Model cubic)
        {
            for (ModelGroup group : cubic.getAllGroups())
            {
                if (bone.equals(LimbTarget.boneId(group.id)))
                {
                    return !group.cubes.isEmpty() || !group.meshes.isEmpty();
                }
            }
        }
        else if (instance != null && instance.model instanceof BOBJModel bobj)
        {
            for (BOBJBone other : bobj.getAllBOBJBones())
            {
                if (bone.equals(LimbTarget.boneId(other.name)))
                {
                    return bobj.boneHasWeightOf(other.index, BBSSettings.modifiersGeometryMinWeight.get());
                }
            }
        }

        return false;
    }

    /** Whether some chosen bone hangs from another one of its form that is chosen too, so a modifier that takes a limb whole takes it along. */
    public static boolean isNested(Form owner, Set<String> targets)
    {
        return owner != null && isNested(owner, "", targets);
    }

    /** @return the chosen limbs of a form and of its body parts, and the bones in their lists that hang from them */
    public static Set<String> whole(Form form, Set<String> targets)
    {
        Set<String> whole = new LinkedHashSet<>();

        collectWhole(form, "", targets, whole);

        return whole;
    }

    private static void collectWhole(Form form, String prefix, Set<String> targets, Set<String> out)
    {
        ModelInstance instance = modelOf(form);

        if (targets.contains(prefix + LimbTarget.SELF_SEGMENT))
        {
            out.add(prefix + LimbTarget.SELF_SEGMENT);
        }

        for (String bone : FormUtilsClient.getBones(form))
        {
            if (isChosen(instance, bone, prefix, targets))
            {
                out.add(prefix + LimbTarget.boneId(bone));
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                collectWhole(part.getForm(), LimbTarget.childPrefix(prefix, part.getUid()), targets, out);
            }
        }
    }

    /** Whether a bone, or one it hangs from, is chosen. */
    private static boolean isChosen(ModelInstance instance, String bone, String prefix, Set<String> targets)
    {
        boolean chosen = targets.contains(prefix + LimbTarget.boneId(bone));

        for (RigBone above = instance == null ? null : instance.model.getBone(bone); above != null && !chosen; above = above.getParentBone())
        {
            chosen = targets.contains(prefix + LimbTarget.boneId(above.getBoneName()));
        }

        return chosen;
    }

    /** @return the chosen limbs of a form and of its body parts that hang from no other chosen one */
    public static Set<String> outermost(Form form, Set<String> targets)
    {
        Set<String> outermost = new LinkedHashSet<>();

        collectOutermost(form, "", targets, outermost);

        return outermost;
    }

    private static void collectOutermost(Form form, String prefix, Set<String> targets, Set<String> out)
    {
        ModelInstance instance = modelOf(form);

        if (targets.contains(prefix + LimbTarget.SELF_SEGMENT))
        {
            out.add(prefix + LimbTarget.SELF_SEGMENT);

            return;
        }

        if (instance == null)
        {
            mobBonesOf(form).stream().map((bone) -> prefix + LimbTarget.boneId(bone)).filter(targets::contains).forEach(out::add);
        }
        else
        {
            collectOutermost(instance.model, instance.model.getRootGroupKeys(), prefix, targets, out);
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null && !isChosen(instance, part.bone.get(), prefix, targets))
            {
                collectOutermost(part.getForm(), LimbTarget.childPrefix(prefix, part.getUid()), targets, out);
            }
        }
    }

    private static void collectOutermost(IModel model, Collection<String> bones, String prefix, Set<String> targets, Set<String> out)
    {
        for (String bone : bones == null ? List.<String>of() : bones)
        {
            String target = prefix + LimbTarget.boneId(bone);

            if (targets.contains(target))
            {
                out.add(target);
            }
            else
            {
                collectOutermost(model, model.getDirectChildrenKeys(bone), prefix, targets, out);
            }
        }
    }

    private static boolean isNested(Form form, String prefix, Set<String> targets)
    {
        ModelInstance instance = modelOf(form);

        if (instance != null && hasNested(instance.model, instance.model.getRootGroupKeys(), prefix, targets, targets.contains(prefix + LimbTarget.SELF_SEGMENT)))
        {
            return true;
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null && isNested(part.getForm(), LimbTarget.childPrefix(prefix, part.getUid()), targets))
            {
                return true;
            }
        }

        return false;
    }

    private static boolean hasNested(IModel model, Collection<String> bones, String prefix, Set<String> targets, boolean inside)
    {
        if (bones == null)
        {
            return false;
        }

        for (String bone : bones)
        {
            boolean chosen = targets.contains(prefix + LimbTarget.boneId(bone));

            if (inside && chosen || hasNested(model, model.getDirectChildrenKeys(bone), prefix, targets, inside || chosen))
            {
                return true;
            }
        }

        return false;
    }

    private static void collectResolved(Form form, String prefix, Set<String> out)
    {
        out.add(prefix + LimbTarget.SELF_SEGMENT);

        ModelInstance instance = modelOf(form);

        if (instance != null)
        {
            collectBoneIds(instance.model, instance.model.getRootGroupKeys(), prefix, out);
        }

        for (String bone : mobBonesOf(form))
        {
            out.add(prefix + LimbTarget.boneId(bone));
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                collectResolved(part.getForm(), LimbTarget.childPrefix(prefix, part.getUid()), out);
            }
        }
    }

    /** @return the bones of a mob form (the names of its skeleton; a nested part is {@code parent.child}), none for any other form */
    public static List<String> mobBonesOf(Form form)
    {
        if (form instanceof MobForm && FormUtilsClient.getRenderer(form) instanceof MobFormRenderer renderer)
        {
            return renderer.getBones();
        }

        return List.of();
    }

    private static void collectBoneIds(IModel model, Collection<String> bones, String prefix, Set<String> out)
    {
        if (bones == null)
        {
            return;
        }

        for (String bone : bones)
        {
            if (bone == null || bone.isEmpty())
            {
                continue;
            }

            out.add(prefix + LimbTarget.boneId(bone));
            collectBoneIds(model, model.getDirectChildrenKeys(bone), prefix, out);
        }
    }

    private static void emitBones(
        UIBoneTreeList list,
        IModel model,
        Collection<String> bones,
        String prefix,
        int depth,
        int lines,
        Predicate<String> hidden,
        Set<String> shown
    )
    {
        List<String> visible = new ArrayList<>();

        appendVisibleBones(model, bones, hidden, visible);

        for (int i = 0; i < visible.size(); i++)
        {
            String bone = visible.get(i);
            boolean last = i == visible.size() - 1;
            String path = prefix + LimbTarget.boneId(bone);

            list.addCustomRow(path, bone, depth, lines, last);
            shown.add(path);

            int childLines = TreeGuides.childLines(lines, depth, last);

            emitBones(list, model, model.getDirectChildrenKeys(bone), prefix, depth + 1, childLines, hidden, shown);
        }
    }

    /**
     * Same hoist as {@code UIBoneTreeList} boneNodes: hidden bones omit their
     * row and promote children to this level.
     */
    private static void appendVisibleBones(
        IModel model,
        Collection<String> bones,
        Predicate<String> hidden,
        List<String> out
    )
    {
        if (bones == null)
        {
            return;
        }

        for (String bone : bones)
        {
            if (bone == null || bone.isEmpty())
            {
                continue;
            }

            if (hidden != null && hidden.test(bone))
            {
                appendVisibleBones(model, model.getDirectChildrenKeys(bone), hidden, out);
            }
            else
            {
                out.add(bone);
            }
        }
    }
}
