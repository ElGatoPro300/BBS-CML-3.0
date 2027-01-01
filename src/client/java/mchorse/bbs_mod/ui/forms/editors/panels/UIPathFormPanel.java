package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.path.UIPathPoints;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;

import java.util.function.Consumer;

public class UIPathFormPanel extends UIFormPanel<PathForm> implements UIPathPoints.Host
{
    private final UIToggle closed;
    private final UIToggle smooth;
    private final UIToggle upright;
    private final UITrackpad detail;
    private final UICirculate shape;
    private final UITrackpad width;
    private final UITrackpad sides;
    private final UIToggle smoothSides;
    private final UIToggle shading;
    private final UIColor color;
    private final UITrackpad repeatX;
    private final UITrackpad repeatY;
    private final UITrackpad offsetX;
    private final UITrackpad offsetY;
    /** What only a path with a shape has. */
    private final UIElement look;
    private final UIElement tube;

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

        this.shape = new UICirculate((b) ->
        {
            this.form.shape.set(b.getValue());
            this.showLook();
        });
        this.shape.addLabel(UIKeys.FORMS_PATH_SHAPE_NONE);
        this.shape.addLabel(UIKeys.FORMS_PATH_SHAPE_TUBE);
        this.shape.addLabel(UIKeys.FORMS_PATH_SHAPE_BAND);
        this.width = new UITrackpad((v) -> this.form.width.set(v.floatValue())).limit(0D, 64D).increment(0.1D);
        this.sides = new UITrackpad((v) -> this.form.sides.set(v.intValue())).limit(3D, 32D, true);
        this.smoothSides = new UIToggle(UIKeys.FORMS_SHAPE_SMOOTH, (b) -> this.form.smoothSides.set(b.getValue()));
        this.shading = new UIToggle(UIKeys.FORMS_EDITORS_BILLBOARD_SHADING, (b) -> this.form.shading.set(b.getValue()));
        this.color = new UIColor((c) -> this.form.color.set(Color.rgba(c))).withAlpha();
        this.repeatX = new UITrackpad((v) -> this.form.repeatX.set(v.floatValue())).increment(0.25D);
        this.repeatX.tooltip(UIKeys.FORMS_PATH_REPEAT_TOOLTIP);
        this.repeatY = new UITrackpad((v) -> this.form.repeatY.set(v.floatValue())).increment(0.25D);
        this.repeatY.tooltip(UIKeys.FORMS_PATH_REPEAT_TOOLTIP);
        this.offsetX = new UITrackpad((v) -> this.form.offsetX.set(v.floatValue())).increment(0.1D);
        this.offsetX.tooltip(UIKeys.FORMS_PATH_OFFSET_TOOLTIP);
        this.offsetY = new UITrackpad((v) -> this.form.offsetY.set(v.floatValue())).increment(0.1D);
        this.offsetY.tooltip(UIKeys.FORMS_PATH_OFFSET_TOOLTIP);

        UIButton texture = new UIButton(UIKeys.FORMS_EDITORS_BILLBOARD_PICK_TEXTURE, (b) ->
            UITexturePicker.open(this.getContext(), this.form.texture.get(), (link) -> this.form.texture.set(link)));

        this.tube = UI.column(5, 0, UI.label(UIKeys.FORMS_PATH_SIDES), this.sides, this.smoothSides);
        this.look = UI.column(5, 0,
            texture, this.color, UI.label(UIKeys.FORMS_PATH_WIDTH), this.width, this.tube,
            UI.label(UIKeys.FORMS_PATH_REPEAT), UI.row(this.repeatX, this.repeatY),
            UI.label(UIKeys.FORMS_PATH_OFFSET), UI.row(this.offsetX, this.offsetY),
            this.shading);
    }

    @Override
    public void startEdit(PathForm form)
    {
        super.startEdit(form);

        this.closed.setValue(form.closed.get());
        this.smooth.setValue(form.smooth.get());
        this.upright.setValue(form.upright.get());
        this.detail.setValue(form.detail.get());
        this.shape.setValue(form.shape.get());
        this.width.setValue(form.width.get());
        this.sides.setValue(form.sides.get());
        this.smoothSides.setValue(form.smoothSides.get());
        this.shading.setValue(form.shading.get());
        this.color.setColor(form.color.get().getARGBColor());
        this.repeatX.setValue(form.repeatX.get());
        this.repeatY.setValue(form.repeatY.get());
        this.offsetX.setValue(form.offsetX.get());
        this.offsetY.setValue(form.offsetY.get());

        this.points = new UIPathPoints(this);
        this.points.transform.enableHotkeys();
        this.points.transform.hotkeyDrag(() -> this.editor.editor == null ? null : this.editor.editor.buildHotkeyDrag(this.points.transform));

        this.options.removeAll();
        this.options.add(this.points, this.closed.marginTop(8), this.smooth, this.upright);
        this.options.add(UI.label(UIKeys.FORMS_PATH_DETAIL).marginTop(6), this.detail);
        this.options.add(UI.label(UIKeys.FORMS_PATH_SHAPE).marginTop(8), this.shape);
        this.showLook();
    }

    private void showLook()
    {
        this.look.removeFromParent();

        if (this.form.hasShape())
        {
            this.tube.setVisible(this.form.shape.get() == PathForm.SHAPE_TUBE);
            this.options.add(this.look);
        }

        this.options.resize();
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
