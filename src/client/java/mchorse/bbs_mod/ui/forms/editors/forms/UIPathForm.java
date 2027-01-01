package mchorse.bbs_mod.ui.forms.editors.forms;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.PathHandles;
import mchorse.bbs_mod.forms.path.PathPointTracks;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.panels.UIPathFormPanel;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.StringUtils;

public class UIPathForm extends UIForm<PathForm>
{
    public final UIPathFormPanel path;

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
    public void finishEdit()
    {
        super.finishEdit();

        if (this.form != null)
        {
            this.form.editedPoint = "";
        }
    }

    @Override
    protected String bonePath()
    {
        String path = FormUtils.getPath(this.form);

        if (this.path.points == null)
        {
            return path;
        }

        String point = this.path.points.getPoint();
        PathHandles.Side side = this.path.points.getSide();

        /* The handles are there once the panel has told the form which point it edits */
        return StringUtils.combinePaths(path, side == null || !this.form.editedPoint.equals(point) ? PathPointTracks.getBone(point) : PathPointTracks.getHandleBone(point, side));
    }

    @Override
    public TransformSpace getGizmoSpace()
    {
        return this.path.points == null ? super.getGizmoSpace() : this.path.points.transform.getSpace();
    }
}
