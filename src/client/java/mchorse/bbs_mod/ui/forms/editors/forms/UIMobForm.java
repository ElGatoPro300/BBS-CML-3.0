package mchorse.bbs_mod.ui.forms.editors.forms;

import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.panels.UIMobFormPanel;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.pose.UIPoseEditor;

public class UIMobForm extends UIForm<MobForm>
{
    public UIMobForm()
    {
        super();

        UIMobFormPanel panel = new UIMobFormPanel(this);
        panel.poseEditor.transform.hotkeyDrag(() -> this.editor == null ? null : this.editor.buildHotkeyDrag(panel.poseEditor.transform));
        this.defaultPanel = panel;

        this.registerPanel(this.defaultPanel, UIKeys.FORMS_EDITORS_MOB_TITLE, Icons.MORPH);
        this.registerDefaultPanels();
    }

    @Override
    public UIPoseEditor getPoseEditor()
    {
        return ((UIMobFormPanel) this.defaultPanel).poseEditor;
    }

    @Override
    public UIPropTransform getEditableTransform()
    {
        return this.getPoseEditor().transform;
    }
}
