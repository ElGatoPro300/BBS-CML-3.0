package mchorse.bbs_mod.ui.forms.editors.forms;

import mchorse.bbs_mod.forms.forms.ParticleGroupForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.panels.UIParticleGroupFormPanel;
import mchorse.bbs_mod.ui.utils.icons.Icons;

public class UIParticleGroupForm extends UIForm<ParticleGroupForm>
{
    public UIParticleGroupForm()
    {
        super();

        this.defaultPanel = new UIParticleGroupFormPanel(this);

        this.registerPanel(this.defaultPanel, UIKeys.FORMS_EDITORS_PARTICLE_GROUP_TITLE, Icons.PARTICLE);
        this.registerDefaultPanels();
    }
}
