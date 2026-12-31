package mchorse.bbs_mod.ui.forms.editors.forms;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.PathPointTracks;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.panels.UIPathFormPanel;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.StringUtils;

public class UIPathForm extends UIForm<PathForm>
{
    private final UIPathFormPanel path;

    public UIPathForm()
    {
        super();

        this.path = new UIPathFormPanel(this);
        this.defaultPanel = this.path;

        this.registerPanel(this.defaultPanel, UIKeys.FORMS_PATH_TITLE, Icons.CURVES);
        this.registerDefaultPanels();
    }

    /** The points are moved as the bones of a model are. */
    @Override
    public UIPropTransform getPoseGizmoTransform()
    {
        return this.path.points == null ? null : this.path.points.transform;
    }

    @Override
    protected String bonePath()
    {
        String path = FormUtils.getPath(this.form);

        return this.path.points == null ? path : StringUtils.combinePaths(path, PathPointTracks.getBone(this.path.points.getPoint()));
    }

    @Override
    public TransformSpace getGizmoSpace()
    {
        return this.path.points == null ? super.getGizmoSpace() : this.path.points.transform.getSpace();
    }
}
