package mchorse.bbs_mod.ui.forms.editors.forms;

import mchorse.bbs_mod.forms.forms.ParticleStreamForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.panels.UIParticleStreamFormPanel;
import mchorse.bbs_mod.ui.utils.icons.Icons;

public class UIParticleStreamForm extends UIForm<ParticleStreamForm>
{
    public UIParticleStreamForm()
    {
        super();

        this.defaultPanel = new UIParticleStreamFormPanel(this);

        this.registerPanel(this.defaultPanel, UIKeys.FORMS_EDITORS_PARTICLE_STREAM_TITLE, Icons.PARTICLE);
        this.registerDefaultPanels();
    }
}
