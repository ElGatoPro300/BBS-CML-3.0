package mchorse.bbs_mod.ui.forms.editors.forms;

import mchorse.bbs_mod.forms.forms.VideoForm;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.panels.UIVideoFormPanel;
import mchorse.bbs_mod.ui.utils.icons.Icons;

public class UIVideoForm extends UIForm<VideoForm>
{
    public UIVideoForm()
    {
        this.defaultPanel = new UIVideoFormPanel(this);
        this.registerPanel(this.defaultPanel, UIKeys.C_CLIP.get("bbs:video"), Icons.VIDEO_CAMERA);
        this.registerDefaultPanels();
        this.defaultPanel.keys().register(Keys.FORMS_PICK_TEXTURE, () ->
        {
            this.setPanel(this.defaultPanel);
            ((UIVideoFormPanel) this.defaultPanel).pick.clickItself();
        });
    }
}
