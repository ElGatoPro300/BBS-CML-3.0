package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.models.editor.ModelSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * The bones the model leaves out of its bone and pose lists ({@code disabledBones}), as the tree of the bones of the model with a check box each: a checked bone is a hidden one, so the list is
 * the setting as it is. The bones do not depend on each other (a hidden bone does not hide its children), and the model is still drawn with all of them.
 */
final class UIModelHiddenBones
{
    private static final int HEIGHT = 160;

    private final UIModelSettingsPanel panel;

    UIModelHiddenBones(UIModelSettingsPanel panel)
    {
        this.panel = panel;
    }

    /** Checks every bone, or none: the list and the setting take the same bones. */
    private void setAll(ModelSettings settings, UIBoneTreeList bones, List<String> checked)
    {
        this.panel.change(() -> settings.disabledBones.set(new HashSet<>(checked)));
        bones.setCurrent(checked);
    }

    /** @return the section of the hidden bones of the model, or {@code null} when the model is not loaded */
    UISection create(ModelSettings settings)
    {
        ModelInstance instance = BBSModClient.getModels().getModel(settings.getId());

        if (instance == null || instance.model == null)
        {
            return null;
        }

        UIBoneTreeList bones = new UIBoneTreeList((checked) -> this.panel.change(() -> settings.disabledBones.set(new HashSet<>(checked)))).checks();

        bones.background();
        bones.fillBones(instance.model, null);
        bones.setCurrent(new ArrayList<>(settings.disabledBones.get()));
        bones.tooltip(UIKeys.MODELS_HIDDEN_BONES_TOOLTIP);
        bones.h(HEIGHT);

        UIIcon hideAll = new UIIcon(Icons.INVISIBLE, (b) -> this.setAll(settings, bones, new ArrayList<>(instance.model.getAllGroupKeys())));
        UIIcon showAll = new UIIcon(Icons.VISIBLE, (b) -> this.setAll(settings, bones, new ArrayList<>()));

        hideAll.tooltip(UIKeys.MODELS_HIDDEN_BONES_HIDE_ALL);
        showAll.tooltip(UIKeys.MODELS_HIDDEN_BONES_SHOW_ALL);

        return new UISection(UIKeys.MODELS_HIDDEN_BONES, UI.row(5, 0, 20, hideAll, showAll), bones);
    }
}
