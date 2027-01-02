package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.PathCurveKind;
import mchorse.bbs_mod.forms.path.PathHandles;
import mchorse.bbs_mod.forms.path.PathPointTracks;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.path.PathDrawTool;
import mchorse.bbs_mod.ui.film.path.UIPathPoints;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;

public class UIPathFormPanel extends UIFormPanel<PathForm>
{
    private final UIToggle draw;
    private final UIToggle closed;
    private final UICirculate curve;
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

        this.draw = new UIToggle(UIKeys.FORMS_PATH_DRAW, (b) ->
        {
            if (this.getDrawTool() != null)
            {
                this.getDrawTool().toggle();
            }
        });
        this.draw.tooltip(UIKeys.FORMS_PATH_DRAW_TOOLTIP);
        this.closed = new UIToggle(UIKeys.FORMS_PATH_CLOSED, (b) -> this.form.closed.set(b.getValue()));
        /* In the order of PathCurveKind */
        this.curve = new UICirculate((b) -> this.setCurve(PathCurveKind.values()[b.getValue()]));
        this.curve.addLabel(UIKeys.FORMS_PATH_CURVE_THROUGH);
        this.curve.addLabel(UIKeys.FORMS_PATH_CURVE_BEZIER);
        this.curve.addLabel(UIKeys.FORMS_PATH_CURVE_STRAIGHT);
        this.curve.addLabel(UIKeys.FORMS_PATH_CURVE_ATTRACTED);
        this.curve.tooltip(UIKeys.FORMS_PATH_CURVE_TOOLTIP);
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

    /** The handles of a Bezier curve start as the curve there was, and all of it is one undo step. */
    private void setCurve(PathCurveKind kind)
    {
        PathCurveKind from = this.form.getCurveKind();

        BaseValue.edit(this.form, IValueListener.FLAG_UNMERGEABLE, (form) ->
        {
            if (kind == PathCurveKind.BEZIER)
            {
                form.points.editHandles((points) -> PathHandles.keepShape(points, from));
            }

            form.curveKind.set(kind.id);
        });
    }

    @Override
    public void startEdit(PathForm form)
    {
        /* An undo starts it again */
        String point = this.points == null ? "" : this.points.getPoint();
        PathHandles.Side side = this.points == null ? null : this.points.getSide();

        super.startEdit(form);

        this.closed.setValue(form.closed.get());
        this.curve.setValue(form.getCurveKind().ordinal());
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

        this.points = new UIPathPoints(form);
        this.points.pickHandle(point, side);
        this.points.transform.enableHotkeys();
        this.points.transform.hotkeyDrag(() -> this.editor.editor == null ? null : this.editor.editor.buildHotkeyDrag(this.points.transform));

        this.options.removeAll();
        this.options.add(this.draw, this.points, UI.label(UIKeys.FORMS_PATH_CURVE).marginTop(8), this.curve, this.closed, this.upright);
        this.options.add(UI.label(UIKeys.FORMS_PATH_DETAIL).marginTop(6), this.detail);
        this.options.add(UI.label(UIKeys.FORMS_PATH_SHAPE).marginTop(8), this.shape);
        this.showLook();
    }

    /** Draws the path in the view, or null when there is no view. */
    private PathDrawTool getDrawTool()
    {
        return this.editor.editor == null ? null : this.editor.editor.renderer.getPathTool();
    }

    @Override
    public void render(UIContext context)
    {
        PathDrawTool tool = this.getDrawTool();

        /* Both change from the view too */
        this.draw.setEnabled(tool != null && tool.isAvailable());
        this.draw.setValue(tool != null && tool.isActive());
        this.closed.setValue(this.form.closed.get());

        super.render(context);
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
        String point = PathPointTracks.getPoint(bone);

        if (point != null)
        {
            this.points.pickPoint(point);
        }
        else if (PathPointTracks.getHandleSide(bone) != null)
        {
            this.points.pickHandle(PathPointTracks.getHandlePoint(bone), PathPointTracks.getHandleSide(bone));
        }
    }
}
