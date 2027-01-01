package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.cubic.bend.BoneBends;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.ik.IKBones;
import mchorse.bbs_mod.models.editor.ModelSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The limbs that get bones for the IK ({@code ik_bones}). Turning it on checks the arms and the legs, and shows every bone whose joint the IK
 * can fold: in a model with a face that is also the eyelids, the lips or the fingers.
 */
final class UIModelIKBones extends UIElement
{
    private static final int HEIGHT = 100;

    private final IModelSettingsHost panel;
    private final ModelSettings settings;
    private final Model model;
    private final UIToggle toggle;
    private final UIBoneTreeList limbs;
    private final UIText empty = new UIText(UIKeys.MODELS_BENDS_IK_BONES_EMPTY).color(Colors.LIGHTER_GRAY, true);

    UIModelIKBones(IModelSettingsHost panel, ModelSettings settings, Model model)
    {
        this.panel = panel;
        this.settings = settings;
        this.model = model;

        this.toggle = new UIToggle(UIKeys.MODELS_BENDS_IK_BONES, (b) -> this.turn(b.getValue()));
        this.toggle.tooltip(UIKeys.MODELS_BENDS_IK_BONES_TOOLTIP);
        this.toggle.setValue(!settings.ikBones.get().isEmpty());

        this.limbs = new UIBoneTreeList((checked) -> this.set(checked)).checks();
        this.limbs.background();
        this.limbs.tooltip(UIKeys.MODELS_BENDS_IK_BONES_LIMBS_TOOLTIP);
        this.limbs.h(HEIGHT);

        this.column(UIConstants.MARGIN).vertical().stretch();
        this.add(this.toggle, this.empty, this.limbs);
        this.fill();
    }

    /** Shows the limbs as the edited bends have them. */
    void fill()
    {
        Set<String> hidden = new HashSet<>();

        for (ModelGroup group : this.model.getOrderedGroups())
        {
            if (!this.isLimb(group))
            {
                hidden.add(group.id);
            }
        }

        this.limbs.fillBones(this.model, hidden);
        this.limbs.setCurrent(new ArrayList<>(this.settings.ikBones.get()));
        this.limbs.setVisible(this.toggle.getValue() && !this.limbs.getList().isEmpty());
        this.empty.setVisible(this.toggle.getValue() && this.limbs.getList().isEmpty());
    }

    private boolean isLimb(ModelGroup group)
    {
        return IKBones.isLimb(group, BoneBends.read(group, this.settings.bends.get()));
    }

    private void turn(boolean on)
    {
        List<String> checked = new ArrayList<>();

        if (on)
        {
            for (ModelGroup group : this.model.getOrderedGroups())
            {
                if (this.isLimb(group) && IKBones.isArmOrLeg(group))
                {
                    checked.add(group.id);
                }
            }
        }

        this.set(checked);
        this.fill();
        this.getParentContainer().resize();
    }

    private void set(List<String> checked)
    {
        this.panel.change(() -> this.settings.ikBones.set(new HashSet<>(checked)));
    }
}
