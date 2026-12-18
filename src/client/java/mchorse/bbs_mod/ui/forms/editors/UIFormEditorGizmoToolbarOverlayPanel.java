package mchorse.bbs_mod.ui.forms.editors;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.settings.ui.UIToolbarOrderOverlayPanel;
import mchorse.bbs_mod.ui.UIKeys;

/**
 * Customize form-editor gizmo toolbar order/visibility — adapted from 2.2.
 */
public class UIFormEditorGizmoToolbarOverlayPanel extends UIToolbarOrderOverlayPanel
{
    public UIFormEditorGizmoToolbarOverlayPanel(Runnable onChange)
    {
        super(
            UIKeys.FORMS_EDITOR_GIZMO_TOOLBAR_TITLE,
            UIKeys.FORMS_EDITOR_GIZMO_TOOLBAR_HINT,
            BBSSettings.editorFormGizmoToolbar,
            FormEditorGizmoToolbarButtons::getIcon,
            FormEditorGizmoToolbarButtons::getTooltip,
            onChange
        );
    }
}
