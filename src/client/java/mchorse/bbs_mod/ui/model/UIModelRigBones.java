package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.ik.RigBones;
import mchorse.bbs_mod.models.editor.ModelSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** The controls a model gets for its eyes ({@code ik_looks}). */
final class UIModelRigBones extends UIElement
{
    private static final int HEIGHT = 100;

    private final IModelSettingsHost panel;
    private final ModelSettings settings;
    private final Model model;
    private final UIBoneTreeList eyes;

    UIModelRigBones(IModelSettingsHost panel, ModelSettings settings, Model model)
    {
        this.panel = panel;
        this.settings = settings;
        this.model = model;

        UIToggle looks = new UIToggle(UIKeys.MODELS_BENDS_IK_LOOKS, (b) -> this.turnLooks(b.getValue()));

        looks.tooltip(UIKeys.MODELS_BENDS_IK_LOOKS_TOOLTIP);
        looks.setValue(!settings.ikLooks.get().isEmpty());

        this.eyes = new UIBoneTreeList((checked) -> this.setLooks(checked)).checks();
        this.eyes.background();
        this.eyes.fillBones(model, null);
        this.eyes.setCurrent(new ArrayList<>(settings.ikLooks.get()));
        this.eyes.h(HEIGHT);
        this.eyes.setVisible(looks.getValue());

        this.column(UIConstants.MARGIN).vertical().stretch();
        this.add(looks, this.eyes);
    }

    private void turnLooks(boolean on)
    {
        List<String> checked = on ? RigBones.findEyes(this.model) : List.of();

        this.setLooks(checked);
        this.eyes.setCurrent(new ArrayList<>(checked));
        this.eyes.setVisible(on);
        this.getParentContainer().resize();
    }

    private void setLooks(List<String> checked)
    {
        this.panel.change(() -> this.settings.ikLooks.set(new HashSet<>(checked)));
    }
}
