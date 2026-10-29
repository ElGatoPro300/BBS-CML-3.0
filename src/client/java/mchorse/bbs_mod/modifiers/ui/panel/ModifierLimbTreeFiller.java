package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.TreeGuides;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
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
        list.beginCustomFill();

        Set<String> shown = new HashSet<>();

        if (nodeForm != null)
        {
            String selfId = prefix + LimbTarget.SELF_SEGMENT;

            list.addCustomRow(selfId, UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_SELF.get(), 0, 0, false);
            shown.add(selfId);

            ModelInstance instance = modelOf(nodeForm);

            if (instance != null)
            {
                Collection<String> hidden = instance.getEffectiveDisabledBones();
                Predicate<String> hide = showHidden || hidden == null || hidden.isEmpty() ? null : hidden::contains;

                emitBones(list, instance.model, instance.model.getRootGroupKeys(), prefix, 0, 0, hide, shown);
            }
            else
            {
                emitMobBones(list, mobBonesOf(nodeForm), prefix, shown);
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

    /**
     * The bones of a mob as a tree: a name with a dot is the child of the bone before the last dot, when that bone exists. Each bone is
     * its own target, as in a model; the children are only listed under it.
     */
    private static void emitMobBones(UIBoneTreeList list, List<String> bones, String prefix, Set<String> shown)
    {
        List<String> sorted = new ArrayList<>(bones);

        sorted.sort(String::compareTo);

        Set<String> known = new HashSet<>(sorted);
        List<String> roots = new ArrayList<>();

        for (String bone : sorted)
        {
            if (!known.contains(parentOf(bone)))
            {
                roots.add(bone);
            }
        }

        emitMobLevel(list, sorted, known, roots, prefix, 0, 0, shown);
    }

    private static void emitMobLevel(UIBoneTreeList list, List<String> sorted, Set<String> known, List<String> level, String prefix, int depth, int lines, Set<String> shown)
    {
        for (int i = 0; i < level.size(); i++)
        {
            String bone = level.get(i);
            boolean last = i == level.size() - 1;
            String path = prefix + LimbTarget.boneId(bone);
            List<String> children = new ArrayList<>();

            for (String other : sorted)
            {
                if (parentOf(other).equals(bone))
                {
                    children.add(other);
                }
            }

            list.addCustomRow(path, bone.substring(bone.lastIndexOf('.') + 1), depth, lines, last);
            shown.add(path);
            emitMobLevel(list, sorted, known, children, prefix, depth + 1, TreeGuides.childLines(lines, depth, last), shown);
        }
    }

    private static String parentOf(String bone)
    {
        int dot = bone.lastIndexOf('.');

        return dot < 0 ? "" : bone.substring(0, dot);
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
