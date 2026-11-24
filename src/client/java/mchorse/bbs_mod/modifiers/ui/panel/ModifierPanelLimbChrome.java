package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierTargetRelink;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.ui.limb.UIFormTreeSelector;
import mchorse.bbs_mod.modifiers.ui.limb.UIModifierLimbSelector;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Manages the Limb-scope bone/part tree, geometry selection actions, compact limb weight row,
 * and orphan target re-linking for {@link UIModifierPanel}.
 */
final class ModifierPanelLimbChrome
{
    /**
     * The form of the tree each modifier had picked (instance id to body-part chain). The inspector is rebuilt around a change
     * (a key written by ticking a bone), and a new panel would start at the owner form again, losing the form the user was working in.
     */
    private static final Map<String, String> LIMB_NODE_MEMORY = new HashMap<>();

    private final UIModifierPanel panel;
    private boolean showHiddenBones;
    private boolean suppressLimbWeightSync;
    /** Body-part chain of the form picked in the limb tree ({@code ""} = owner form). */
    private String limbNodePrefix = "";

    ModifierPanelLimbChrome(UIModifierPanel panel)
    {
        this.panel = panel;
    }

    UIModifierLimbSelector.Actions createActions()
    {
        return new UIModifierLimbSelector.Actions()
        {
            @Override
            public void hiddenBones(boolean shown)
            {
                ModifierPanelLimbChrome.this.showHiddenBones = shown;
                ModifierPanelLimbChrome.this.panel.keepScroll(ModifierPanelLimbChrome.this::fillBoneTree);
            }

            @Override
            public void selectAll()
            {
                ModifierPanelLimbChrome.this.panel.keepScroll(() ->
                    ModifierPanelLimbChrome.this.selectLimbs((id) -> ModifierPanelLimbChrome.this.isBoneRow(id) || ModifierPanelLimbChrome.this.panel.isLimbChecked(id)));
            }

            @Override
            public void deselectAll()
            {
                ModifierPanelLimbChrome.this.panel.keepScroll(() ->
                    ModifierPanelLimbChrome.this.selectLimbs((id) -> !ModifierPanelLimbChrome.this.isBoneRow(id) && ModifierPanelLimbChrome.this.panel.isLimbChecked(id)));
            }

            @Override
            public void selectGeometry()
            {
                ModifierPanelLimbChrome.this.panel.keepScroll(() ->
                    ModifierPanelLimbChrome.this.selectLimbs((id) -> ModifierPanelLimbChrome.this.panel.isLimbChecked(id) || ModifierPanelLimbChrome.this.isBoneRow(id) && ModifierPanelLimbChrome.this.hasGeometry(id)));
            }

            @Override
            public void deselectGeometry()
            {
                ModifierPanelLimbChrome.this.panel.keepScroll(() ->
                    ModifierPanelLimbChrome.this.selectLimbs((id) -> ModifierPanelLimbChrome.this.panel.isLimbChecked(id) && !(ModifierPanelLimbChrome.this.isBoneRow(id) && ModifierPanelLimbChrome.this.hasGeometry(id))));
            }
        };
    }

    void resetPrefix()
    {
        this.limbNodePrefix = "";
    }

    void restorePrefixForInstance(String instanceId)
    {
        this.limbNodePrefix = LIMB_NODE_MEMORY.getOrDefault(instanceId, "");
    }

    void setLimbPrefix(String prefix)
    {
        this.limbNodePrefix = prefix;

        if (this.panel.modifier != null)
        {
            LIMB_NODE_MEMORY.put(this.panel.modifier.instanceId.get(), prefix);
        }
    }

    Form selectedLimbForm()
    {
        UIFormTreeSelector.Node node = this.panel.limbSelector.tree.getSelected();

        return node == null ? null : node.form();
    }

    String selectedLimbPrefix()
    {
        return this.limbNodePrefix == null ? "" : this.limbNodePrefix;
    }

    boolean isBoneRow(String target)
    {
        if (!this.panel.listsBones())
        {
            return !this.panel.bones.isOrphan(target);
        }

        String prefix = this.selectedLimbPrefix();
        String local = target.startsWith(prefix) ? target.substring(prefix.length()) : target;

        return local.startsWith(LimbTarget.LIMB_SEGMENT + "/") && !this.panel.bones.isOrphan(target);
    }

    /** Whether a bone of the tree draws something: cubes or meshes, or for a BOBJ model, weights on the mesh. */
    boolean hasGeometry(String target)
    {
        Form form = this.selectedLimbForm();
        ModelInstance instance = form == null ? null : ModifierLimbTreeFiller.modelOf(form);

        if (instance == null)
        {
            return false;
        }

        String prefix = this.selectedLimbPrefix();
        String local = target.startsWith(prefix) ? target.substring(prefix.length()) : target;

        if (instance.model instanceof Model cubic)
        {
            for (ModelGroup group : cubic.getAllGroups())
            {
                if (local.equals(LimbTarget.boneId(group.id)))
                {
                    return !group.cubes.isEmpty() || !group.meshes.isEmpty();
                }
            }
        }
        else if (instance.model instanceof BOBJModel bobj)
        {
            for (BOBJBone bone : bobj.getAllBOBJBones())
            {
                if (local.equals(LimbTarget.boneId(bone.name)))
                {
                    return bobj.boneHasWeightOf(bone.index, BBSSettings.modifiersGeometryMinWeight.get());
                }
            }
        }

        return false;
    }

    void selectLimbs(Predicate<String> accept)
    {
        if (this.panel.modifier == null)
        {
            return;
        }

        List<String> selected = new ArrayList<>();

        for (String id : ModifierLimbTreeFiller.visibleTargetIds(this.panel.bones))
        {
            if (id != null && !id.isEmpty() && (accept.test(id) || this.panel.bones.isOrphan(id) && this.panel.isLimbChecked(id)))
            {
                selected.add(id);
            }
        }

        this.panel.bones.setCurrent(selected);
        this.writeTargets(selected);
        this.refreshLimbWeightChrome();
        this.panel.onLimbSelectionChanged();
    }

    void writeTargets(List<String> selected)
    {
        if (this.panel.modifier == null || this.panel.suppressTargetSync)
        {
            return;
        }

        Set<String> visible = ModifierLimbTreeFiller.visibleTargetIds(this.panel.bones);

        if (this.panel.animatableSink != null)
        {
            this.writeKeyedTargets(visible, selected);

            return;
        }

        Set<String> merged = ModifierLimbTreeFiller.mergeTargets(
            this.panel.modifier.targetFilter.targets.get(),
            visible,
            selected
        );

        this.panel.modifier.targetFilter.targets.set(merged);
    }

    private void writeKeyedTargets(Set<String> visible, List<String> selected)
    {
        Set<String> selectedSet = selected == null
            ? Collections.emptySet()
            : new HashSet<>(selected);
        Set<String> formTargets = this.panel.modifier.targetFilter.targets.get();
        boolean started = false;

        try
        {
            for (String id : visible)
            {
                if (id == null || id.isEmpty())
                {
                    continue;
                }

                boolean wantOn = selectedSet.contains(id);
                boolean wasOn = this.readTargetWeight(id, formTargets) >= ModifierTargetWeights.ON_THRESHOLD;

                if (wantOn == wasOn)
                {
                    continue;
                }

                if (!started)
                {
                    this.panel.animatableSink.beginEdit();
                    started = true;
                }

                if (wantOn)
                {
                    this.panel.animatableSink.writeFloat("targets/" + id, 1F);
                }
                else
                {
                    this.panel.animatableSink.clearFloatChannel("targets/" + id);
                }
            }
        }
        finally
        {
            if (started)
            {
                this.panel.animatableSink.endEdit();
            }
        }
    }

    void removeLimbChrome()
    {
        this.panel.onLimbTreeRemoved();
        this.panel.limbSection.removeFromParent();
        this.panel.limbWeightRow.removeFromParent();
    }

    void mountLimbWeightRow()
    {
        this.panel.limbWeightRow.removeFromParent();

        if (!this.shouldOfferCompactLimbWeight() || this.panel.limbSection.getParent() != this.panel)
        {
            this.panel.limbWeightRow.setVisible(false);

            return;
        }

        this.panel.addAfter(this.panel.limbSection, this.panel.limbWeightRow);
        this.refreshLimbWeightChrome();
    }

    private boolean shouldOfferCompactLimbWeight()
    {
        if (this.panel.animatableSink == null || this.panel.modifier == null)
        {
            return false;
        }

        if (BBSSettings.modifiersShowCompanionTracks == null
            || !BBSSettings.modifiersShowCompanionTracks.get())
        {
            return false;
        }

        if (this.panel.animatableSink.getMaps() == null)
        {
            return false;
        }

        if (BBSSettings.editorLayoutSettings == null)
        {
            return true;
        }

        return BBSSettings.editorLayoutSettings.isModifierTrackFolded(
            ModifiersConstants.modifierTrackFoldKey(this.panel.modifier.instanceId.get()), true
        );
    }

    String getFocusedLimb()
    {
        return this.panel.bones.getFocusedId();
    }

    void restoreFocusedLimb(String id)
    {
        if (id != null && !id.isEmpty() && !id.equals(this.panel.bones.getFocusedId()))
        {
            this.panel.bones.setFocusedId(id);
        }
    }

    void refreshLimbWeightChrome()
    {
        if (this.panel.limbWeightRow == null)
        {
            return;
        }

        boolean offer = this.shouldOfferCompactLimbWeight()
            && this.panel.limbSection.getParent() == this.panel;
        String focus = this.panel.bones.getFocusedId();
        boolean checked = offer && !focus.isEmpty() && this.panel.isLimbChecked(focus);

        if (offer && this.panel.limbWeightRow.getParent() != this.panel && this.panel.limbSection.getParent() == this.panel)
        {
            this.panel.addAfter(this.panel.limbSection, this.panel.limbWeightRow);
        }

        if (!offer && this.panel.limbWeightRow.getParent() == this.panel)
        {
            this.panel.limbWeightRow.removeFromParent();
            this.panel.relayoutInspector();
        }

        boolean wasVisible = this.panel.limbWeightRow.isVisible();

        this.panel.limbWeightRow.setVisible(checked);

        if (wasVisible != checked)
        {
            this.panel.relayoutInspector();
        }

        if (!checked)
        {
            return;
        }

        Set<String> formTargets = this.panel.modifier == null
            ? Collections.emptySet()
            : this.panel.modifier.targetFilter.targets.get();
        float weight = this.readTargetWeight(focus, formTargets);

        this.suppressLimbWeightSync = true;

        try
        {
            this.panel.limbWeight.setValue(weight);
        }
        finally
        {
            this.suppressLimbWeightSync = false;
        }
    }

    boolean isLimbChecked(String limbPath)
    {
        if (limbPath == null || limbPath.isEmpty())
        {
            return false;
        }

        for (String id : this.panel.bones.getCurrent())
        {
            if (limbPath.equals(id))
            {
                return true;
            }
        }

        return false;
    }

    void writeFocusedLimbWeight(float value)
    {
        if (this.suppressLimbWeightSync || this.panel.animatableSink == null || this.panel.modifier == null)
        {
            return;
        }

        String focus = this.panel.bones.getFocusedId();

        if (focus.isEmpty() || !this.panel.isLimbChecked(focus))
        {
            return;
        }

        this.panel.animatableSink.writeFloat("targets/" + focus, value);
    }

    void fillBoneTree()
    {
        boolean previous = this.panel.suppressTargetSync;

        this.panel.suppressTargetSync = true;

        double listScroll = this.panel.bones.scroll.getScroll();

        try
        {
            Set<String> targets = this.panel.modifier == null
                ? Collections.emptySet()
                : this.panel.modifier.targetFilter.targets.get();

            this.panel.limbSelector.tree.setForm(this.panel.form, this.limbNodePrefix);
            UIFormTreeSelector.Node node = this.panel.limbSelector.tree.getSelected();
            ModelInstance shownModel = node == null ? null : ModifierLimbTreeFiller.modelOf(node.form());
            boolean hidesBones = shownModel != null && !shownModel.getEffectiveDisabledBones().isEmpty();

            this.panel.limbSelector.setBonesListed(this.panel.listsBones(), hidesBones);
            this.setLimbPrefix(node == null ? "" : node.prefix());

            ModifierLimbTreeFiller.fillNode(
                this.panel.bones,
                node == null ? null : node.form(),
                this.limbNodePrefix,
                targets,
                ModifierLimbTreeFiller.resolveTree(this.panel.form),
                this.showHiddenBones,
                this.panel.listsBones(),
                this.panel.limbSelfLabel()
            );
            this.applySinkBoneChecks();
            this.restoreBoneListScroll(listScroll);
        }
        finally
        {
            this.panel.suppressTargetSync = previous;
        }
    }

    boolean getShowHiddenBones()
    {
        return this.showHiddenBones;
    }

    void restoreShowHiddenBones(boolean shown)
    {
        if (this.showHiddenBones == shown)
        {
            return;
        }

        this.showHiddenBones = shown;
        this.panel.limbSelector.setShowingHidden(shown);

        if (this.panel.limbSection.getParent() == this.panel)
        {
            this.panel.keepScroll(this::fillBoneTree);
        }
    }

    double getBoneListScroll()
    {
        return this.panel.bones.scroll.getScroll();
    }

    void restoreBoneListScroll(double scroll)
    {
        this.panel.bones.scroll.setScroll(scroll);
        this.panel.bones.scroll.clamp();
    }

    void fillBoneContextMenu(ContextMenuManager menu)
    {
        UIContext context = this.panel.getContext();
        UIFormTreeSelector.Node node = this.panel.limbSelector.tree.getSelected();

        if (context == null || this.panel.modifier == null || node == null)
        {
            return;
        }

        String id = this.panel.bones.getIdAtCursor(context);
        String chain = ModifierTargetRelink.chainOf(id);

        if (!this.panel.bones.isOrphan(id) || chain == null)
        {
            return;
        }

        Set<String> targets = this.panel.modifier.targetFilter.targets.get();
        Set<String> resolved = ModifierLimbTreeFiller.resolveTree(this.panel.form);
        Map<String, String> one = ModifierTargetRelink.plan(targets, resolved, chain, node.prefix(), id);
        Map<String, String> all = ModifierTargetRelink.plan(targets, resolved, chain, node.prefix(), null);

        if (!one.isEmpty())
        {
            menu.action(Icons.REFRESH, UIKeys.FORMS_EDITORS_MODIFIERS_RELINK_ONE, () -> this.relinkTargets(one));
        }

        if (all.size() > 1)
        {
            menu.action(Icons.REFRESH, UIKeys.FORMS_EDITORS_MODIFIERS_RELINK_ALL, () -> this.relinkTargets(all));
        }
    }

    private void relinkTargets(Map<String, String> renames)
    {
        if (this.panel.modifier == null)
        {
            return;
        }

        if (this.panel.markUndoUnmergeable != null)
        {
            this.panel.markUndoUnmergeable.run();
        }

        ModifierKeyframeMaps maps = this.panel.animatableSink == null ? null : this.panel.animatableSink.getMaps();

        ModifierTargetRelink.apply(
            this.panel.modifier.targetFilter, maps, this.panel.modifier.instanceId.get(), renames
        );
        this.fillBoneTree();
    }

    void onLimbNodeSelected(UIFormTreeSelector.Node node)
    {
        this.setLimbPrefix(node.prefix());
        this.panel.bones.clearFocus();
        this.panel.keepScroll(this::fillBoneTree);
        /* Another form of the tree is another list: it starts at the top */
        this.restoreBoneListScroll(0D);
        this.panel.scopeChrome.syncFormNotice();
        this.panel.relayoutInspector();
    }

    void applySinkBoneChecks()
    {
        if (this.panel.animatableSink == null || this.panel.modifier == null)
        {
            return;
        }

        Set<String> formTargets = this.panel.modifier.targetFilter.targets.get();
        List<String> checked = new ArrayList<>();

        for (String id : ModifierLimbTreeFiller.visibleTargetIds(this.panel.bones))
        {
            if (this.readTargetWeight(id, formTargets) >= ModifierTargetWeights.ON_THRESHOLD)
            {
                checked.add(id);
            }
        }

        boolean previous = this.panel.suppressTargetSync;

        this.panel.suppressTargetSync = true;

        try
        {
            this.panel.bones.setCurrent(checked);
        }
        finally
        {
            this.panel.suppressTargetSync = previous;
        }

        this.refreshLimbWeightChrome();
        this.panel.onLimbSelectionChanged();
    }

    private float readTargetWeight(String limbPath, Set<String> formTargets)
    {
        float formDefault = ModifierTargetWeights.formDefaultWeight(formTargets, limbPath);

        if (this.panel.animatableSink == null)
        {
            return formDefault;
        }

        return this.panel.animatableSink.readFloat("targets/" + limbPath, formDefault);
    }
}
