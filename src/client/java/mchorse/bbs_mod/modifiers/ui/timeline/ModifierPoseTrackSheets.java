package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.overlay.OverlayPoseTracks;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierLimbTreeFiller;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.core.ValuePose;
import mchorse.bbs_mod.settings.values.core.ValueTransform;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.replays.PoseBoneHierarchy;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.KeyframeTrackCatalog;
import mchorse.bbs_mod.ui.utils.TreeGuides;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The tracks of an Pose Overlay in the timeline, under the group of the modifier: the Pose base of a form and one track per bone,
 * with the tracks of each body part in a subgroup of their own so the ones of a form never mix with the ones of another. The scope
 * decides which there are: the Form scope lists every bone of the owner form; the Limb scope (Tracks) lists the ones ticked in the
 * list of the inspector. A track that has keys is always listed, so switching the scope never hides data.
 */
final class ModifierPoseTrackSheets
{
    private ModifierPoseTrackSheets()
    {
    }

    static void append(ModifierTrackGroup group, Modifier modifier, ModifierKeyframeMaps maps, int color, ValueEditorLayout layout, Form root)
    {
        String instanceId = modifier.instanceId.get();
        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
        Map<String, List<String>> byChain = new TreeMap<>();

        for (String id : visible(modifier, maps, bank, root))
        {
            LimbTarget target = LimbTarget.parse(id);

            if (target != null)
            {
                byChain.computeIfAbsent(chainPrefix(target.getChain()), (key) -> new ArrayList<>()).add(id);
            }
        }

        for (Map.Entry<String, List<String>> entry : byChain.entrySet())
        {
            String prefix = entry.getKey();
            Form node = formAt(root, prefix);
            List<UIKeyframeSheet> sheets = tracksOf(entry.getValue(), node, maps, instanceId, bank, color);

            if (node == null)
            {
                sheets.forEach(group::add);

                continue;
            }

            /* Every form has a subgroup of its own, the owner too, so the tracks of a form never mix with the ones of another */
            ModifierCompanionTrackGroup part = ModifierCompanionTrackGroup.perTarget(
                instanceId, ModifierKeyframePaths.poseTrackParam(prefix.isEmpty() ? LimbTarget.SELF_SEGMENT : prefix), IKey.constant(node.getDisplayName()), color
            );

            part.collapsed = layout != null && layout.isModifierTrackFolded(part.foldKey(), false);
            sheets.forEach(part::add);
            group.add(part);
        }
    }

    /**
     * The tracks of one form: the base first, then the bones nested as the rig nests them (a bone under the nearest bone above it that
     * has a track), each with the colour of its parent as the bone tracks of a replay have it.
     */
    private static List<UIKeyframeSheet> tracksOf(List<String> ids, Form node, ModifierKeyframeMaps maps, String instanceId, ModifierKeyframeBank bank, int color)
    {
        List<UIKeyframeSheet> sheets = new ArrayList<>();
        Map<String, String> byBone = new TreeMap<>();

        for (String id : ids)
        {
            LimbTarget target = LimbTarget.parse(id);

            if (target != null && target.isSelf())
            {
                UIKeyframeSheet base = sheet(maps, instanceId, bank, id, node, color);

                /* The root of the tree: the bones hang from it and fold with it, as they do from the pose track of a form */
                base.boneMeta = TreeGuides.Meta.ROOT;
                sheets.add(base);
            }
            else if (target != null)
            {
                byBone.put(target.getBone(), id);
            }
        }

        PoseBoneHierarchy.Tree tree = node == null ? null : PoseBoneHierarchy.of(node, true);
        List<PoseBoneHierarchy.Node> roots = tree == null ? new ArrayList<>() : listed(tree.roots(), byBone.keySet());

        /* The bones the rig does not know (a track that outlived its bone) go last, by name */
        Set<String> known = new LinkedHashSet<>();

        collect(roots, known);
        byBone.keySet().stream().filter((bone) -> !known.contains(bone)).forEach((bone) -> roots.add(new PoseBoneHierarchy.Node(bone)));

        /* The colours go by the whole rig, not by the bones listed, so a bone keeps its colour whatever the scope lists */
        Map<String, Integer> byParent = new HashMap<>();
        int[] hue = new int[1];
        PoseBoneHierarchy.Tree rig = node == null ? null : PoseBoneHierarchy.of(node, false);

        if (rig != null)
        {
            colorParents(rig.roots(), rig, byParent, hue);
        }

        emit(roots, 1, 0, tree, byBone, node, maps, instanceId, bank, byParent, hue, sheets);

        return sheets;
    }

    /** Gives each parent of the rig its colour in the order the bone tracks of a replay would: the first parent met takes the first hue. */
    private static void colorParents(List<PoseBoneHierarchy.Node> nodes, PoseBoneHierarchy.Tree rig, Map<String, Integer> byParent, int[] hue)
    {
        for (PoseBoneHierarchy.Node node : nodes)
        {
            String parent = rig.parentOf().apply(node.id);

            byParent.computeIfAbsent(parent == null ? "" : parent, (key) -> PoseBoneHierarchy.trackColor(hue[0]++));
            colorParents(node.children, rig, byParent, hue);
        }
    }

    /** The bones of the rig that have a track, in the shape of the rig: one without a track gives its place to the ones below it. */
    private static List<PoseBoneHierarchy.Node> listed(List<PoseBoneHierarchy.Node> nodes, Set<String> bones)
    {
        List<PoseBoneHierarchy.Node> result = new ArrayList<>();

        for (PoseBoneHierarchy.Node node : nodes)
        {
            List<PoseBoneHierarchy.Node> children = listed(node.children, bones);

            if (bones.contains(node.id))
            {
                PoseBoneHierarchy.Node copy = new PoseBoneHierarchy.Node(node.id);

                copy.children.addAll(children);
                result.add(copy);
            }
            else
            {
                result.addAll(children);
            }
        }

        return result;
    }

    private static void collect(List<PoseBoneHierarchy.Node> nodes, Set<String> out)
    {
        for (PoseBoneHierarchy.Node node : nodes)
        {
            out.add(node.id);
            collect(node.children, out);
        }
    }

    private static void emit(List<PoseBoneHierarchy.Node> nodes, int depth, int lines, PoseBoneHierarchy.Tree tree, Map<String, String> byBone, Form form,
        ModifierKeyframeMaps maps, String instanceId, ModifierKeyframeBank bank, Map<String, Integer> byParent, int[] hue, List<UIKeyframeSheet> out)
    {
        for (int i = 0; i < nodes.size(); i++)
        {
            PoseBoneHierarchy.Node node = nodes.get(i);
            boolean last = i == nodes.size() - 1;
            String parent = tree == null ? null : tree.parentOf().apply(node.id);
            int color = byParent.computeIfAbsent(parent == null ? "" : parent, (key) -> PoseBoneHierarchy.trackColor(hue[0]++));
            UIKeyframeSheet sheet = sheet(maps, instanceId, bank, byBone.get(node.id), form, color);

            sheet.boneMeta = new TreeGuides.Meta(depth, lines, last);
            out.add(sheet);
            emit(node.children, depth + 1, TreeGuides.childLines(lines, depth, last), tree, byBone, form, maps, instanceId, bank, byParent, hue, out);
        }
    }

    /** The key under which the choice to list the tracks of the bones a model hides is kept (the layout of the editor, as the folds are). */
    private static String hiddenKey(String baseSheetId)
    {
        return "pose_hidden:" + baseSheetId;
    }

    /** @param baseSheetId the id of the track of the base of the pose, the one the eye is on */
    static boolean showsHidden(String baseSheetId)
    {
        return BBSSettings.editorLayoutSettings != null && BBSSettings.editorLayoutSettings.isModifierTrackFolded(hiddenKey(baseSheetId), false);
    }

    static void toggleHidden(String baseSheetId)
    {
        if (BBSSettings.editorLayoutSettings != null)
        {
            BBSSettings.editorLayoutSettings.setModifierTrackFolded(hiddenKey(baseSheetId), !showsHidden(baseSheetId));
        }
    }

    /** The target ids that get a track: what the scope lists, plus every track that has keys. */
    private static Collection<String> visible(Modifier modifier, ModifierKeyframeMaps maps, ModifierKeyframeBank bank, Form root)
    {
        Set<String> ids = new LinkedHashSet<>();

        if (modifier.targetFilter.getScope() == ModifierScope.LIMB)
        {
            /* The bones ticked in the form editor, and the ones the timeline ticks by keying their weight (their Miembros track) */
            ids.addAll(ModifierTargetWeights.collectCandidatePaths(modifier.targetFilter.targets.get(), maps, modifier.instanceId.get(), bank));
        }
        else if (root != null)
        {
            ids.add(LimbTarget.SELF_SEGMENT);

            ModelInstance model = ModifierLimbTreeFiller.modelOf(root);
            boolean showHidden = model != null && showsHidden(OverlayPoseTracks.pathOf(modifier.instanceId.get(), bank, LimbTarget.SELF_SEGMENT));

            /* The bones of the renderer leave out the ones the model hides: with the eye on, every bone of the rig is listed */
            Collection<String> bones = showHidden ? model.model.getGroupKeysInHierarchyOrder() : FormUtilsClient.getBones(root);

            for (String bone : bones)
            {
                ids.add(LimbTarget.boneId(bone));
            }
        }

        String prefix = ModifierKeyframePaths.bankPrefix(modifier.instanceId.get(), bank);

        maps.forEachPath((path) ->
        {
            if (path.startsWith(prefix) && ModifierKeyframePaths.isPoseTrackPath(path))
            {
                KeyframeChannel<?> channel = maps.get(path);

                if (channel != null && !channel.isEmpty())
                {
                    ids.add(ModifierKeyframePaths.extractPoseTrackTarget(path));
                }
            }
        });

        return ids;
    }

    private static UIKeyframeSheet sheet(ModifierKeyframeMaps maps, String instanceId, ModifierKeyframeBank bank, String id, Form node, int color)
    {
        String path = OverlayPoseTracks.pathOf(instanceId, bank, id);
        boolean base = OverlayPoseTracks.isBase(id);
        KeyframeChannel channel = maps.getOrCreate(path, OverlayPoseTracks.factoryOf(id));
        LimbTarget target = LimbTarget.parse(id);
        IKey title = base ? UIKeys.FORMS_EDITORS_MODIFIERS_POSE_BASE : IKey.constant(PoseBoneHierarchy.shortName(node, target.getBone()));

        /*
         * The value that tells the editor which form the track is about (its bones, whether it is a mob), and a neutral one for the
         * keys that are inserted: an overlay key starts at "no change", not at the pose the form has now.
         */
        BaseValue pose = node == null ? null : node.get("pose");
        BaseValueBasic property = null;

        if (pose != null)
        {
            if (base)
            {
                ValuePose neutral = new ValuePose(path, new Pose());

                neutral.setParent(pose);
                property = neutral;
            }
            else
            {
                ValueTransform neutral = new ValueTransform(path, new PoseTransform());

                neutral.setParent(pose);
                property = neutral;
            }
        }

        /* The base of the pose is the pose track of a form: it has the colour of that one, not the one of the modifier */
        return new UIKeyframeSheet(path, title, base ? KeyframeTrackCatalog.color("pose") : color, false, channel, property, !base);
    }

    private static String chainPrefix(List<String> chain)
    {
        String prefix = "";

        for (String uid : chain)
        {
            prefix = LimbTarget.childPrefix(prefix, uid);
        }

        return prefix;
    }

    /** The form at the end of a chain prefix below the owner, or {@code null} when it no longer resolves. */
    private static Form formAt(Form root, String prefix)
    {
        Form current = root;
        LimbTarget target = LimbTarget.parse(prefix + LimbTarget.SELF_SEGMENT);

        if (target == null)
        {
            return null;
        }

        for (String uid : target.getChain())
        {
            BodyPart part = current == null ? null : current.parts.findByUid(uid);

            current = part == null ? null : part.getForm();
        }

        return current;
    }
}
