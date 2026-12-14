package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.Animator;
import mchorse.bbs_mod.models.editor.ModelSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.pose.UIActionsConfigEditor;

import java.util.LinkedHashSet;
import java.util.Set;

/** Model defaults reuse the form action editor and the shared preview pipeline. */
final class UIModelAnimations
{
    final UIScrollView view = UI.scrollView(5, 5);
    private final IModelSettingsHost panel;
    private final UIActionsConfigEditor editor;
    private final UIToggle preview;
    private String selected = "idle";
    private final UIModelGecko gecko;
    private UISection geckoSection;
    private ModelInstance loaded;

    UIModelAnimations(IModelSettingsHost panel)
    {
        this.panel = panel;
        this.gecko = new UIModelGecko(panel);
        this.editor = new UIActionsConfigEditor(panel::beginChange, panel::endChange);
        this.preview = new UIToggle(UIKeys.ACTIONS_PREVIEW, b -> this.updatePreview());
        this.editor.selection = role ->
        {
            this.selected = role;
            this.updatePreview();
        };
        this.view.add(this.preview, this.editor);
    }

    void fill(ModelSettings settings)
    {
        this.view.setVisible(settings != null);
        if (settings == null) return;
        ModelInstance model = BBSModClient.getModels().getModel(settings.getId());
        this.loaded = model;
        Set<String> roles = new LinkedHashSet<>(new Animator().getActions());
        roles.addAll(settings.actions.get().actions.keySet());
        this.editor.setConfigs(settings.actions.get(), model == null ? null : model.animations.animations.keySet(), roles);

        if (this.geckoSection != null)
        {
            this.geckoSection.removeFromParent();
        }

        this.geckoSection = this.gecko.create(settings);
        this.view.add(this.geckoSection);
        this.view.resize();
    }

    void refresh(ModelSettings settings)
    {
        if (settings != null && this.loaded != BBSModClient.getModels().getModel(settings.getId())) this.fill(settings);
    }

    private void updatePreview()
    {
        this.panel.preview().previewAction(this.preview.getValue() ? this.selected : null);
    }
}
