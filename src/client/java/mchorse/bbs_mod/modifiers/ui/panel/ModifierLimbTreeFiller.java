package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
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

        Set<String> resolved = resolveOwnerTargets(form, boneNames);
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
        }

        list.orphans(orphans, (id) -> UIKeys.FORMS_EDITORS_MODIFIERS_NOT_FOUND);
        list.drillable(drillable, onDrill);
        list.finishCustomFill();

        list.setCurrent(new ArrayList<>(targets));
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

        LimbTarget parsed = LimbTarget.parse(limbPath);
        String bone = parsed == null ? "" : parsed.getBone();
        Set<String> shown = new HashSet<>();

        list.addCustomRow(UIBoneTreeList.BACK_ID, UIBoneTreeList.BACK_ID, 0, 0, false);
        list.addCustomRow(limbPath, bone, 0, 0, false);
        shown.add(limbPath);

        List<BodyPart> parts = partsOnBone(form, bone);

        for (int i = 0; i < parts.size(); i++)
        {
            BodyPart part = parts.get(i);
            String path = LimbTarget.bodyPartSelfId(part.getId());
            String label = bodyPartLabel(part);

            list.addCustomRow(path, label, 1, 0, i == parts.size() - 1);
            shown.add(path);
        }

        list.onBack(onBack);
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

    public static Set<String> visibleTargetIds(UIBoneTreeList list)
    {
        Set<String> ids = new HashSet<>();

        for (String id : list.getList())
        {
            if (!UIBoneTreeList.BACK_ID.equals(id))
            {
                ids.add(id);
            }
        }

        return ids;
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
                if (id == null || id.isEmpty() || UIBoneTreeList.BACK_ID.equals(id))
                {
                    continue;
                }

                next.add(id);
            }
        }

        return next;
    }

    /**
     * Every target id of the owner form that currently resolves: its model bones
     * plus the base transform of each of its body parts.
     */
    private static Set<String> resolveOwnerTargets(Form form, Set<String> boneNames)
    {
        Set<String> resolved = new HashSet<>();

        for (String bone : boneNames)
        {
            resolved.add(LimbTarget.boneId(bone));
        }

        if (form != null)
        {
            for (BodyPart part : form.parts.getAllTyped())
            {
                resolved.add(LimbTarget.bodyPartSelfId(part.getId()));
            }
        }

        return resolved;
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
            String path = LimbTarget.boneId(bone);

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
