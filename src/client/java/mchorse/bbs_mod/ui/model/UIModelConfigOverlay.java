package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.models.editor.ModelSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextEditor;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;

/** Explicit access to format-specific and addon config fields without dropping them on save. */
final class UIModelConfigOverlay extends UIOverlayPanel
{
    UIModelConfigOverlay(UIModelSettingsPanel panel, ModelSettings settings)
    {
        super(IKey.constant("config.json"));
        this.resizable(300, 200);
        UITextEditor editor = new UITextEditor(null);
        editor.background();
        editor.setText(DataToString.toString(settings.toData(), true));
        editor.relative(this.content).xy(5, 5).w(1F, -10).h(1F, -35);
        UIButton apply = new UIButton(UIKeys.GENERAL_SAVE, button ->
        {
            MapType data = DataToString.mapFromString(editor.getText());
            if (data == null)
            {
                this.getContext().notifyError(UIKeys.GENERAL_ERROR);
                return;
            }
            panel.change(() -> settings.fromData(data));
            panel.refill();
            this.close();
        });
        apply.relative(this.content).x(5).y(1F, -25).w(1F, -10).h(20);
        this.content.add(editor, apply);
    }
}
