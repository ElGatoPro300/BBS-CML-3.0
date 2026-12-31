package mchorse.bbs_mod.ui.forms.editors.forms;

import mchorse.bbs_mod.forms.forms.ShapeForm;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.panels.UIShapeFormPanel;
import mchorse.bbs_mod.ui.utils.icons.Icons;

public class UIShapeForm extends UIForm<ShapeForm>
{
    private final UIShapeFormPanel shape;

    public UIShapeForm()
    {
        super();

        this.shape = new UIShapeFormPanel(this);
        this.defaultPanel = this.shape;

        this.registerPanel(this.defaultPanel, UIKeys.FORMS_SHAPE_TITLE, Icons.SPHERE);
        this.registerDefaultPanels();

        this.defaultPanel.keys().register(Keys.FORMS_PICK_TEXTURE, () ->
        {
            if (this.view != this.shape)
            {
                this.setPanel(this.shape);
            }

            this.shape.pick.clickItself();
        });
    }
}
