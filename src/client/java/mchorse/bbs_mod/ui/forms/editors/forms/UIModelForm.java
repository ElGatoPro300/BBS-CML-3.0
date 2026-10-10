package mchorse.bbs_mod.ui.forms.editors.forms;

import mchorse.bbs_mod.BBSFeatures;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.panels.UIActionsFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.UIFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.UIModelFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.UIModelIKFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.UIModelPhysicsFormPanel;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.pose.UIPoseEditor;

public class UIModelForm extends UIForm<ModelForm>
{
    public UIModelFormPanel modelPanel;

    public UIModelForm()
    {
        this.modelPanel = new UIModelFormPanel(this);
        this.modelPanel.poseEditor.transform.hotkeyDrag(() -> this.editor == null ? null : this.editor.buildHotkeyDrag(this.modelPanel.poseEditor.transform));
        this.defaultPanel = this.modelPanel;

        this.registerPanel(this.defaultPanel, UIKeys.FORMS_EDITORS_MODEL_POSE, Icons.POSE);

        if (BBSFeatures.MODEL_FORM_IK_UI)
        {
            this.registerPanel(new UIModelIKFormPanel(this), UIKeys.FORMS_EDITORS_MODEL_IK, Icons.IK);
        }

        if (BBSFeatures.MODEL_FORM_PHYSICS_UI)
        {
            this.registerPanel(new UIModelPhysicsFormPanel(this), UIKeys.FORMS_EDITORS_MODEL_PHYSICS_TITLE, Icons.PHYSICS);
        }

        this.registerPanel(new UIActionsFormPanel(this), UIKeys.FORMS_EDITORS_ACTIONS_TITLE, Icons.MORE);
        this.registerDefaultPanels();

        this.defaultPanel.keys().register(Keys.FORMS_PICK_TEXTURE, () ->
        {
            if (this.view != this.modelPanel)
            {
                this.setPanel(this.modelPanel);
            }

            this.modelPanel.pick.clickItself();
        });
    }

    @Override
    public UIPoseEditor getPoseEditor()
    {
        return this.modelPanel.poseEditor;
    }

    /**
     * Form-level transform (General panel) — used when gizmo TARGET is FORM (2.2 contract).
     * Pose/bone editing goes through {@link #getPoseGizmoTransform()}.
     */
    @Override
    public UIPropTransform getEditableTransform()
    {
        return this.generalPanel != null ? this.generalPanel.transform : null;
    }

    /** Pose editor transform the gizmo drags when TARGET is POSE. */
    public UIPropTransform getPoseGizmoTransform()
    {
        return this.modelPanel.poseEditor.transform;
    }

    public void showPosePanel()
    {
        this.setPanel(this.modelPanel);
    }

    @Override
    public void setPanel(UIFormPanel<ModelForm> panel)
    {
        super.setPanel(panel);

        if (panel == this.modelPanel && this.editor != null)
        {
            this.editor.disableFormTransformGizmo();
        }
    }
}
