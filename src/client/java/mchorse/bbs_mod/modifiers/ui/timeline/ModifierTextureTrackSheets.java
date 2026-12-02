package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierLinks;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.overlay.OverlayTextureTracks;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierLimbTreeFiller;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.KeyframeTrackCatalog;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The tracks of a Texture Overlay in the timeline, under the group of the modifier, in a subgroup per form: the texture of the
 * form and one track per material of its model. The scope decides which forms there are: the Form scope lists the owner and every
 * body part; the Limb scope the ones ticked in the list of the inspector. A track that has keys is always listed, so switching the
 * scope never hides data.
 */
final class ModifierTextureTrackSheets
{
    private ModifierTextureTrackSheets()
    {
    }

    static void append(ModifierTrackGroup group, Modifier modifier, ModifierKeyframeMaps maps, int color, ValueEditorLayout layout, Form root)
    {
        String instanceId = modifier.instanceId.get();
        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);

        for (Map.Entry<String, Set<String>> entry : visible(modifier, maps, bank, root).entrySet())
        {
            String chain = entry.getKey();
            Form node = OverlayTextureTracks.formAt(root, chain);

            if (node == null)
            {
                entry.getValue().forEach((id) -> group.add(sheet(maps, instanceId, bank, id, null, color)));

                continue;
            }

            ModifierCompanionTrackGroup part = ModifierCompanionTrackGroup.perTarget(
                instanceId, ModifierKeyframePaths.textureTrackParam(chain + LimbTarget.SELF_SEGMENT), IKey.constant(node.getDisplayName()), color
            );

            part.collapsed = layout != null && layout.isModifierTrackFolded(part.foldKey(), false);
            entry.getValue().forEach((id) -> part.add(sheet(maps, instanceId, bank, id, node, color)));
            group.add(part);
        }
    }

    /** The track ids that get a track, by the chain of their form: what the scope lists, plus every track that has keys. */
    private static Map<String, Set<String>> visible(Modifier modifier, ModifierKeyframeMaps maps, ModifierKeyframeBank bank, Form root)
    {
        Map<String, Set<String>> byChain = new TreeMap<>();

        if (modifier.targetFilter.getScope() == ModifierScope.LIMB)
        {
            for (String id : ModifierTargetWeights.collectCandidatePaths(modifier.targetFilter.targets.get(), maps, modifier.instanceId.get(), bank))
            {
                LimbTarget target = LimbTarget.parse(id);
                OverlayTextureTracks.Target track = target != null && target.isSelf() ? OverlayTextureTracks.parse(id) : null;

                if (track != null)
                {
                    addForm(byChain, OverlayTextureTracks.formAt(root, track.chain()), track.chain());
                }
            }
        }
        else
        {
            addTree(byChain, root, "");
        }

        String prefix = ModifierKeyframePaths.bankPrefix(modifier.instanceId.get(), bank);

        maps.forEachPath((path) ->
        {
            if (!path.startsWith(prefix) || !ModifierKeyframePaths.isTextureTrackPath(path))
            {
                return;
            }

            KeyframeChannel<?> channel = maps.get(path);
            String id = ModifierKeyframePaths.extractTextureTrackTarget(path);
            OverlayTextureTracks.Target track = OverlayTextureTracks.parse(id);

            if (track != null && channel != null && !channel.isEmpty())
            {
                byChain.computeIfAbsent(track.chain(), (key) -> new LinkedHashSet<>()).add(id);
            }
        });

        return byChain;
    }

    private static void addTree(Map<String, Set<String>> byChain, Form form, String chain)
    {
        if (form == null)
        {
            return;
        }

        addForm(byChain, form, chain);

        for (BodyPart part : form.parts.getAllTyped())
        {
            addTree(byChain, part.getForm(), LimbTarget.childPrefix(chain, part.getUid()));
        }
    }

    /** The tracks of one form: its texture first, then the materials of its model. A form with no texture has none. */
    private static void addForm(Map<String, Set<String>> byChain, Form form, String chain)
    {
        if (OverlayTextureTracks.textureOf(form) == null)
        {
            return;
        }

        String formId = chain + LimbTarget.SELF_SEGMENT;
        Set<String> ids = byChain.computeIfAbsent(chain, (key) -> new LinkedHashSet<>());
        ModelInstance model = ModifierLimbTreeFiller.modelOf(form);

        ids.add(formId);

        if (model != null)
        {
            for (String material : model.getMaterialNames())
            {
                ids.add(OverlayTextureTracks.materialId(formId, material));
            }
        }
    }

    private static UIKeyframeSheet sheet(ModifierKeyframeMaps maps, String instanceId, ModifierKeyframeBank bank, String id, Form node, int color)
    {
        String path = OverlayTextureTracks.pathOf(instanceId, bank, id);
        OverlayTextureTracks.Target track = OverlayTextureTracks.parse(id);
        boolean base = track.material().isEmpty();
        KeyframeChannel<?> channel = maps.getOrCreate(path, KeyframeFactories.LINK);
        ValueLink texture = node == null ? null : OverlayTextureTracks.valueOf(node, track.material());
        /* A key that is inserted starts with no image, which lets what is below through, not with the texture the form has now */
        ValueLink neutral = new ValueLink(path, ModifierLinks.NONE);

        if (texture != null)
        {
            neutral.setParent(texture);
        }

        IKey title = base ? UIKeys.FORMS_EDITORS_MODIFIERS_TEXTURE_BASE : materialTitle(track.material());

        return new UIKeyframeSheet(path, title, base ? KeyframeTrackCatalog.color("texture") : color, false, channel, neutral);
    }

    /** The name of the material, which is data of the model; a key that is not one is shown as it is. */
    private static IKey materialTitle(String key)
    {
        return IKey.constant(OverlayTextureTracks.materialName(key));
    }
}
