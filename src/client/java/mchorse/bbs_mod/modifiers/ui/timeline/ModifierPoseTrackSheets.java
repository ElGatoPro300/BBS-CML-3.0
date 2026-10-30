package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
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
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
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
            List<String> bones = node == null ? List.of() : FormUtilsClient.getBones(node);
            List<String> ids = entry.getValue();

            ids.sort(Comparator.comparingInt((String id) -> order(id, bones)).thenComparing(Comparator.naturalOrder()));

            List<UIKeyframeSheet> sheets = new ArrayList<>();

            for (String id : ids)
            {
                sheets.add(sheet(maps, instanceId, bank, id, node, color));
            }

            if (prefix.isEmpty())
            {
                sheets.forEach(group::add);

                continue;
            }

            ModifierCompanionTrackGroup part = ModifierCompanionTrackGroup.perTarget(
                instanceId, ModifierKeyframePaths.poseTrackParam(prefix), IKey.constant(node == null ? prefix : node.getDisplayName()), color
            );

            part.collapsed = layout != null && layout.isModifierTrackFolded(part.foldKey(), false);
            sheets.forEach(part::add);
            group.add(part);
        }
    }

    /** The target ids that get a track: what the scope lists, plus every track that has keys. */
    private static Collection<String> visible(Modifier modifier, ModifierKeyframeMaps maps, ModifierKeyframeBank bank, Form root)
    {
        Set<String> ids = new LinkedHashSet<>();

        if (modifier.targetFilter.getScope() == ModifierScope.LIMB)
        {
            ids.addAll(modifier.targetFilter.targets.get());
        }
        else if (root != null)
        {
            ids.add(LimbTarget.SELF_SEGMENT);

            ModelInstance model = ModifierLimbTreeFiller.modelOf(root);
            Collection<String> hidden = model == null ? null : model.getEffectiveDisabledBones();

            for (String bone : FormUtilsClient.getBones(root))
            {
                if (hidden == null || !hidden.contains(bone))
                {
                    ids.add(LimbTarget.boneId(bone));
                }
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

    /** The base first, then the bones in the order of the rig (the ones the rig does not know after, by name). */
    private static int order(String id, List<String> bones)
    {
        LimbTarget target = LimbTarget.parse(id);

        if (target == null || target.isSelf())
        {
            return -1;
        }

        int index = bones.indexOf(target.getBone());

        return index < 0 ? Integer.MAX_VALUE : index;
    }

    private static UIKeyframeSheet sheet(ModifierKeyframeMaps maps, String instanceId, ModifierKeyframeBank bank, String id, Form node, int color)
    {
        String path = OverlayPoseTracks.pathOf(instanceId, bank, id);
        boolean base = OverlayPoseTracks.isBase(id);
        KeyframeChannel channel = maps.getOrCreate(path, OverlayPoseTracks.factoryOf(id));
        LimbTarget target = LimbTarget.parse(id);
        IKey title = base ? UIKeys.FORMS_EDITORS_MODIFIERS_POSE_BASE : IKey.constant(target.getBone());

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

        return new UIKeyframeSheet(path, title, color, false, channel, property, !base);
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
