package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.model.ModifierLimbPaths;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.TreeGuides;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Fills the modifier Limb tree: root bones with optional [+] drill into one
 * level of body parts, plus root-only orphan rows.
 */
public final class ModifierLimbTreeFiller
{
    private ModifierLimbTreeFiller()
    {
    }

    public static void fillRoot(
        UIBoneTreeList list,
        Form form,
        IModel model,
        Set<String> targets,
        Consumer<String> onDrill
    )
    {
        fillRoot(list, form, model, null, targets, onDrill);
    }

    /**
     * @param hidden bones to omit (typically {@code ModelInstance#getEffectiveDisabledBones()}),
     *               matching the form-editor bone tree / {@code apply_model_bone_filters}.
     */
    public static void fillRoot(
        UIBoneTreeList list,
        Form form,
        IModel model,
        Collection<String> hidden,
        Set<String> targets,
        Consumer<String> onDrill
    )
    {
        list.beginCustomFill();

        Set<String> boneNames = new HashSet<>();
        Set<String> drillable = new HashSet<>();
        Predicate<String> hide = hidden == null || hidden.isEmpty()
            ? null
            : hidden::contains;

        if (model != null)
        {
            emitBones(list, form, model, model.getRootGroupKeys(), 0, 0, boneNames, drillable, hide);
        }

        Set<String> resolved = ModifierLimbPaths.resolveAll(form, boneNames);
        Set<String> orphans = new HashSet<>();

        for (String target : targets)
        {
            if (ModifierLimbPaths.isBack(target))
            {
                continue;
            }

            if (resolved.contains(target))
            {
                continue;
            }

            /* Legacy bare bone that still exists is not an orphan. */
            if (!target.contains("/") && boneNames.contains(target))
            {
                continue;
            }

            orphans.add(target);
        }

        List<String> orphanRows = new ArrayList<>(orphans);

        orphanRows.sort(String::compareToIgnoreCase);

        for (int i = 0; i < orphanRows.size(); i++)
        {
            String id = orphanRows.get(i);

            list.addCustomRow(id, id, 0, 0, i == orphanRows.size() - 1);
        }

        list.orphans(orphans, (id) -> UIKeys.FORMS_EDITORS_MODIFIERS_NOT_FOUND);
        list.drillable(drillable, onDrill);
        list.finishCustomFill();

        List<String> checked = new ArrayList<>();

        for (String target : targets)
        {
            if (orphans.contains(target))
            {
                checked.add(target);
            }
            else if (!target.contains("/") && boneNames.contains(target))
            {
                checked.add(ModifierLimbPaths.limb(target));
            }
            else if (resolved.contains(target))
            {
                checked.add(target);
            }
        }

        list.setCurrent(checked);
    }

    public static void fillSubtree(
        UIBoneTreeList list,
        Form form,
        String limbPath,
        Set<String> targets,
        Runnable onBack
    )
    {
        list.beginCustomFill();

        String bone = ModifierLimbPaths.boneFromLimbPath(limbPath);

        list.addCustomRow(UIBoneTreeList.BACK_ID, UIBoneTreeList.BACK_ID, 0, 0, false);
        list.addCustomRow(limbPath, bone, 0, 0, false);

        List<BodyPart> parts = partsOnBone(form, bone);

        for (int i = 0; i < parts.size(); i++)
        {
            BodyPart part = parts.get(i);
            String path = ModifierLimbPaths.bodyPart(bone, part.getId());
            String label = bodyPartLabel(part);

            list.addCustomRow(path, label, 1, 0, i == parts.size() - 1);
        }

        list.onBack(onBack);
        list.finishCustomFill();

        List<String> checked = new ArrayList<>();

        for (String target : targets)
        {
            if (limbPath.equals(target) || target.startsWith(limbPath + ModifierLimbPaths.BP_SEGMENT))
            {
                checked.add(target);
            }
            else if (!target.contains("/") && bone.equals(target))
            {
                checked.add(limbPath);
            }
        }

        list.setCurrent(checked);
    }

    public static Set<String> visibleTargetIds(UIBoneTreeList list)
    {
        Set<String> ids = new HashSet<>();

        for (String id : list.getList())
        {
            if (!ModifierLimbPaths.isBack(id))
            {
                ids.add(id);
            }
        }

        return ids;
    }

    /**
     * Replaces targets that belong to the current view; keeps selections from
     * other views. Also drops legacy bare bone names that map to a visible limb path.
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
            for (String id : visible)
            {
                next.remove(id);

                if (ModifierLimbPaths.isLimbPath(id))
                {
                    next.remove(ModifierLimbPaths.boneFromLimbPath(id));
                }
            }
        }

        if (selected != null)
        {
            for (String id : selected)
            {
                if (id == null || id.isEmpty() || ModifierLimbPaths.isBack(id))
                {
                    continue;
                }

                next.add(id);
            }
        }

        return next;
    }

    private static void emitBones(
        UIBoneTreeList list,
        Form form,
        IModel model,
        Collection<String> bones,
        int depth,
        int lines,
        Set<String> boneNames,
        Set<String> drillable,
        Predicate<String> hidden
    )
    {
        List<String> visible = new ArrayList<>();

        appendVisibleBones(model, bones, hidden, visible, boneNames);

        for (int i = 0; i < visible.size(); i++)
        {
            String bone = visible.get(i);
            boolean last = i == visible.size() - 1;
            String path = ModifierLimbPaths.limb(bone);

            list.addCustomRow(path, bone, depth, lines, last);

            if (!partsOnBone(form, bone).isEmpty())
            {
                drillable.add(path);
            }

            int childLines = TreeGuides.childLines(lines, depth, last);

            emitBones(
                list,
                form,
                model,
                model.getDirectChildrenKeys(bone),
                depth + 1,
                childLines,
                boneNames,
                drillable,
                hidden
            );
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
        List<String> out,
        Set<String> boneNames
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

            boneNames.add(bone);

            if (hidden != null && hidden.test(bone))
            {
                appendVisibleBones(model, model.getDirectChildrenKeys(bone), hidden, out, boneNames);
            }
            else
            {
                out.add(bone);
            }
        }
    }

    private static List<BodyPart> partsOnBone(Form form, String bone)
    {
        List<BodyPart> parts = new ArrayList<>();

        if (form == null || bone == null || bone.isEmpty())
        {
            return parts;
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (bone.equals(part.bone.get()))
            {
                parts.add(part);
            }
        }

        return parts;
    }

    private static String bodyPartLabel(BodyPart part)
    {
        Form child = part.getForm();

        if (child != null)
        {
            String name = child.getTrackName("");

            if (name == null || name.isEmpty())
            {
                name = child.getFormIdOrName();
            }

            if (name != null && !name.isEmpty())
            {
                return name;
            }
        }

        return part.getId();
    }
}
