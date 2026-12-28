package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.path.UIPathPoints;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.function.Consumer;

public class UIPathFormPanel extends UIFormPanel<PathForm> implements UIPathPoints.Host
{
    private final UIToggle closed;
    private final UIToggle smooth;
    private final UIToggle upright;
    private final UITrackpad detail;

    /** Made when there is a form, as it always shows a point. */
    public UIPathPoints points;

    public UIPathFormPanel(UIForm editor)
    {
        super(editor);

        this.closed = new UIToggle(UIKeys.FORMS_PATH_CLOSED, (b) -> this.form.closed.set(b.getValue()));
        this.smooth = new UIToggle(UIKeys.FORMS_PATH_SMOOTH, (b) -> this.form.smooth.set(b.getValue()));
        this.smooth.tooltip(UIKeys.FORMS_PATH_SMOOTH_TOOLTIP);
        this.upright = new UIToggle(UIKeys.FORMS_PATH_UPRIGHT, (b) -> this.form.upright.set(b.getValue()));
        this.upright.tooltip(UIKeys.FORMS_PATH_UPRIGHT_TOOLTIP);
        this.detail = new UITrackpad((v) -> this.form.detail.set(v.intValue()));
        this.detail.integer().limit(1D, 64D).tooltip(UIKeys.FORMS_PATH_DETAIL_TOOLTIP);
    }

    @Override
    public void startEdit(PathForm form)
    {
        super.startEdit(form);

        this.closed.setValue(form.closed.get());
        this.smooth.setValue(form.smooth.get());
        this.upright.setValue(form.upright.get());
        this.detail.setValue(form.detail.get());

        this.points = new UIPathPoints(this);
        this.points.transform.enableHotkeys();
        this.points.transform.hotkeyDrag(() -> this.editor.editor == null ? null : this.editor.editor.buildHotkeyDrag(this.points.transform));

        this.options.removeAll();
        this.options.add(this.points, this.closed.marginTop(8), this.smooth, this.upright);
        this.options.add(UI.label(UIKeys.FORMS_PATH_DETAIL).marginTop(6), this.detail);
    }

    @Override
    public void pickBone(String bone)
    {
        int index = PathForm.getPointIndex(bone);

        if (index >= 0)
        {
            this.points.pick(index);
        }
    }

    @Override
    public PathPoints getPoints()
    {
        return this.form.points.getOriginalValue();
    }

    @Override
    public boolean isClosed()
    {
        return this.form.closed.get();
    }

    @Override
    public void preNotify(int flag)
    {
        this.form.points.preNotify(flag);
    }

    @Override
    public void postNotify()
    {
        this.form.points.postNotify();
    }

    @Override
    public void editList(Consumer<PathPoints> edit)
    {
        BaseValue.edit(this.form.points, IValueListener.FLAG_UNMERGEABLE, (value) -> edit.accept(value.getOriginalValue()));
    }
}
