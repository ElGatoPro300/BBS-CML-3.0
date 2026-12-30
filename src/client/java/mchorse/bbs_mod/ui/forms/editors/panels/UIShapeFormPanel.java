package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.ShapeForm;
import mchorse.bbs_mod.forms.shape.ShapeKind;
import mchorse.bbs_mod.forms.shape.ShapeSpec;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;

public class UIShapeFormPanel extends UIFormPanel<ShapeForm>
{
    public final UIButton pick;

    private final UICirculate kind;
    private final UITrackpad detail;
    private final UITrackpad rings;
    private final UITrackpad inner;
    private final UITrackpad roundSize;
    private final UITrackpad roundSegments;
    private final UIToggle closed;
    private final UIToggle smooth;
    private final UIToggle inside;
    private final UIToggle twoSided;
    private final UIColor color;
    private final UIToggle mapped;
    private final UITrackpad repeatX;
    private final UITrackpad repeatY;
    private final UITrackpad offsetX;
    private final UITrackpad offsetY;
    private final UITrackpad pbrNormalIntensity;
    private final UITrackpad pbrSpecularIntensity;

    /** They are filled with what the kind has. */
    private final UIElement body = UI.column(5, 0);
    private final UIElement picture = UI.column(5, 0);

    private static IKey getLabel(ShapeKind kind)
    {
        return switch (kind)
        {
            case CUBE -> UIKeys.FORMS_SHAPE_CUBE;
            case SPHERE -> UIKeys.FORMS_SHAPE_SPHERE;
            case CYLINDER -> UIKeys.FORMS_SHAPE_CYLINDER;
            case CONE -> UIKeys.FORMS_SHAPE_CONE;
            case RING -> UIKeys.FORMS_SHAPE_RING;
            case PLANE -> UIKeys.FORMS_SHAPE_PLANE;
        };
    }

    public UIShapeFormPanel(UIForm editor)
    {
        super(editor);

        this.kind = new UICirculate((b) ->
        {
            this.form.kind.set(ShapeKind.values()[b.getValue()].id);
            this.showUsed();
        });

        for (ShapeKind kind : ShapeKind.values())
        {
            this.kind.addLabel(getLabel(kind));
        }

        this.detail = new UITrackpad((v) -> this.form.detail.set(v.intValue())).limit(ShapeSpec.MIN_DETAIL, ShapeSpec.MAX_DETAIL, true);
        this.rings = new UITrackpad((v) -> this.form.rings.set(v.intValue())).limit(ShapeSpec.MIN_DETAIL, ShapeSpec.MAX_DETAIL, true);
        this.inner = new UITrackpad((v) -> this.form.inner.set(v.floatValue())).limit(0D, 1D).increment(0.05D);
        this.roundSize = new UITrackpad((v) -> this.form.roundSize.set(v.floatValue())).limit(0D, ShapeSpec.MAX_ROUND).increment(0.25D);
        this.roundSize.tooltip(UIKeys.FORMS_EDITORS_MODEL_ROUND_SIZE_TOOLTIP);
        this.roundSegments = new UITrackpad((v) -> this.form.roundSegments.set(v.intValue())).limit(1D, ShapeSpec.MAX_SEGMENTS, true);
        this.roundSegments.tooltip(UIKeys.FORMS_EDITORS_MODEL_ROUND_SEGMENTS_TOOLTIP);
        this.closed = new UIToggle(UIKeys.FORMS_SHAPE_CLOSED, (b) -> this.form.closed.set(b.getValue()));
        this.smooth = new UIToggle(UIKeys.FORMS_SHAPE_SMOOTH, (b) -> this.form.smooth.set(b.getValue()));
        this.inside = new UIToggle(UIKeys.FORMS_SHAPE_INSIDE, (b) -> this.form.inside.set(b.getValue()));
        this.twoSided = new UIToggle(UIKeys.FORMS_SHAPE_TWO_SIDED, (b) -> this.form.twoSided.set(b.getValue()));

        this.pick = new UIButton(UIKeys.FORMS_EDITORS_BILLBOARD_PICK_TEXTURE, (b) ->
        {
            UITexturePicker picker = UITexturePicker.open(this.getContext(), this.form.texture.get(), (link) -> this.form.texture.set(link));

            if (picker != null)
            {
                picker.previewModel(this.form.model.get());
            }
        });
        this.color = new UIColor((c) -> this.form.color.set(Color.rgba(c))).withAlpha();
        this.mapped = new UIToggle(UIKeys.FORMS_SHAPE_MAPPED, (b) ->
        {
            this.form.mapped.set(b.getValue());
            this.showUsed();
        });
        this.mapped.tooltip(UIKeys.FORMS_SHAPE_MAPPED_TOOLTIP);
        this.repeatX = new UITrackpad((v) -> this.form.repeatX.set(v.floatValue())).increment(0.25D);
        this.repeatX.tooltip(UIKeys.FORMS_SHAPE_REPEAT_TOOLTIP);
        this.repeatY = new UITrackpad((v) -> this.form.repeatY.set(v.floatValue())).increment(0.25D);
        this.repeatY.tooltip(UIKeys.FORMS_SHAPE_REPEAT_TOOLTIP);
        this.offsetX = new UITrackpad((v) -> this.form.offsetX.set(v.floatValue())).increment(0.1D);
        this.offsetX.tooltip(UIKeys.FORMS_SHAPE_OFFSET_TOOLTIP);
        this.offsetY = new UITrackpad((v) -> this.form.offsetY.set(v.floatValue())).increment(0.1D);
        this.offsetY.tooltip(UIKeys.FORMS_SHAPE_OFFSET_TOOLTIP);
        this.pbrNormalIntensity = new UITrackpad((v) -> this.form.pbrNormalIntensity.set(v.floatValue())).limit(0D, 4D);
        this.pbrSpecularIntensity = new UITrackpad((v) -> this.form.pbrSpecularIntensity.set(v.floatValue())).limit(0D, 4D);

        this.options.add(
            new UISection(UIKeys.FORMS_SHAPE_TITLE, this.kind, this.body),
            new UISection(UIKeys.FORMS_SHAPE_TEXTURE, this.pick, this.color, this.picture).marginTop(4)
        );
    }

    @Override
    public void startEdit(ShapeForm form)
    {
        super.startEdit(form);

        this.kind.setValue(form.getKind().ordinal());
        this.detail.setValue(form.detail.get());
        this.rings.setValue(form.rings.get());
        this.inner.setValue(form.inner.get());
        this.roundSize.setValue(form.roundSize.get());
        this.roundSegments.setValue(form.roundSegments.get());
        this.closed.setValue(form.closed.get());
        this.smooth.setValue(form.smooth.get());
        this.inside.setValue(form.inside.get());
        this.twoSided.setValue(form.twoSided.get());
        this.color.setColor(form.color.get().getARGBColor());
        this.mapped.setValue(form.mapped.get());
        this.repeatX.setValue(form.repeatX.get());
        this.repeatY.setValue(form.repeatY.get());
        this.offsetX.setValue(form.offsetX.get());
        this.offsetY.setValue(form.offsetY.get());
        this.pbrNormalIntensity.setValue(form.pbrNormalIntensity.get());
        this.pbrSpecularIntensity.setValue(form.pbrSpecularIntensity.get());

        this.showUsed();
    }

    private void showUsed()
    {
        ShapeKind kind = this.form.getKind();

        this.body.removeAll();
        this.picture.removeAll();

        if (this.form.isUsed(this.form.detail))
        {
            this.body.add(UI.label(UIKeys.FORMS_SHAPE_DETAIL), this.detail);
        }

        if (this.form.isUsed(this.form.rings))
        {
            this.body.add(UI.label(UIKeys.FORMS_SHAPE_RINGS), this.rings);
        }

        if (this.form.isUsed(this.form.inner))
        {
            this.body.add(UI.label(UIKeys.FORMS_SHAPE_INNER), this.inner);
        }

        if (kind == ShapeKind.CUBE)
        {
            this.body.add(UI.label(UIKeys.FORMS_EDITORS_MODEL_ROUND_SIZE), this.roundSize);
            this.body.add(UI.label(UIKeys.FORMS_EDITORS_MODEL_ROUND_SEGMENTS), this.roundSegments);
        }

        if (this.form.isUsed(this.form.closed))
        {
            this.body.add(this.closed);
        }

        if (this.form.isUsed(this.form.smooth))
        {
            this.body.add(this.smooth);
        }

        this.body.add(this.inside, this.twoSided);

        if (kind.isMappable())
        {
            this.picture.add(this.mapped);
        }

        if (this.form.isUsed(this.form.repeatX))
        {
            this.picture.add(UI.label(UIKeys.FORMS_PATH_REPEAT), UI.row(this.repeatX, this.repeatY));
            this.picture.add(UI.label(UIKeys.FORMS_PATH_OFFSET), UI.row(this.offsetX, this.offsetY));
        }

        this.picture.add(UI.label(UIKeys.MODEL_MATERIAL_NORMAL), this.pbrNormalIntensity);
        this.picture.add(UI.label(UIKeys.MODEL_MATERIAL_SPECULAR), this.pbrSpecularIntensity);
        this.options.resize();
    }
}
