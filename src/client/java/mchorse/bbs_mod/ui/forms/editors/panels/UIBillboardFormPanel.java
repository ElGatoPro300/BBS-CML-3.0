package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.utils.UICropOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Color;

public class UIBillboardFormPanel<T extends BillboardForm> extends UIFormPanel<T>
{
    public UIButton pick;
    public UIToggle billboard;
    public UIToggle linear;
    public UIToggle mipmap;

    public UIButton openCrop;
    public UIToggle resizeCrop;
    public UIColor color;

    public UITrackpad offsetX;
    public UITrackpad offsetY;
    public UITrackpad rotation;

    public UIToggle shading;

    public UITrackpad pbrNormalIntensity;
    public UITrackpad pbrSpecularIntensity;

    public UITrackpad curve;
    public UICirculate curveAxis;
    public UITrackpad curveSegments;

    public UISection billboardSection;
    public UISection cropSection;
    public UISection uvSection;
    public UISection curveSection;

    public UIBillboardFormPanel(UIForm editor)
    {
        super(editor);

        this.pick = new UIButton(UIKeys.FORMS_EDITORS_BILLBOARD_PICK_TEXTURE, (b) ->
        {
            UITexturePicker.open(this.getContext(), this.form.texture.get(), (l) -> this.form.texture.set(l));
        });
        this.billboard = new UIToggle(UIKeys.FORMS_EDITORS_BILLBOARD_TITLE, false, (b) -> this.form.billboard.set(b.getValue()));
        this.linear = new UIToggle(UIKeys.TEXTURES_LINEAR, false, (b) -> this.form.linear.set(b.getValue()));
        this.mipmap = new UIToggle(UIKeys.TEXTURES_MIPMAP, false, (b) -> this.form.mipmap.set(b.getValue()));
        this.openCrop = new UIButton(UIKeys.FORMS_EDITORS_BILLBOARD_EDIT_CROP, (b) ->
        {
            UIOverlay.addOverlay(this.getContext(), new UICropOverlayPanel(this.form.texture.get(), this.form.crop.get()), 0.5F, 0.5F);
        });
        this.resizeCrop = new UIToggle(UIKeys.FORMS_EDITORS_BILLBOARD_RESIZE_CROP, false, (b) -> this.form.resizeCrop.set(b.getValue()));
        this.color = new UIColor((value) -> this.form.color.set(Color.rgba(value))).direction(Direction.LEFT).withAlpha();

        this.offsetX = new UITrackpad((value) -> this.form.offsetX.set(value.floatValue()));
        this.offsetX.tooltip(UIKeys.FORMS_EDITORS_BILLBOARD_OFFSET_X);
        this.offsetY = new UITrackpad((value) -> this.form.offsetY.set(value.floatValue()));
        this.offsetY.tooltip(UIKeys.FORMS_EDITORS_BILLBOARD_OFFSET_Y);
        this.rotation = new UITrackpad((value) -> this.form.rotation.set(value.floatValue()));
        this.rotation.tooltip(UIKeys.FORMS_EDITORS_BILLBOARD_ROTATION);

        this.shading = new UIToggle(UIKeys.FORMS_EDITORS_BILLBOARD_SHADING, false, (b) -> this.form.shading.set(b.getValue()));

        this.pbrNormalIntensity = new UITrackpad((value) -> this.form.pbrNormalIntensity.set(value.floatValue())).limit(0, 4);
        this.pbrSpecularIntensity = new UITrackpad((value) -> this.form.pbrSpecularIntensity.set(value.floatValue())).limit(0, 4);

        this.curve = new UITrackpad((value) -> this.form.curve.set(value.floatValue())).limit(-360, 360).increment(5D);
        this.curveAxis = new UICirculate((b) -> this.form.curveAxis.set(b.getValue()));
        this.curveAxis.addLabel(UIKeys.FORMS_EDITORS_BILLBOARD_CURVE_AXIS_HORIZONTAL);
        this.curveAxis.addLabel(UIKeys.FORMS_EDITORS_BILLBOARD_CURVE_AXIS_VERTICAL);
        this.curveSegments = new UITrackpad((value) -> this.form.curveSegments.set(value.intValue())).limit(4, 64, true);

        UIElement billboardContent = UI.column(5, 0, this.pick, this.color, this.billboard, this.linear, this.mipmap,
            UI.label(UIKeys.MODEL_MATERIAL_NORMAL), this.pbrNormalIntensity, UI.label(UIKeys.MODEL_MATERIAL_SPECULAR), this.pbrSpecularIntensity);
        this.billboardSection = new UISection(UIKeys.FORMS_EDITORS_BILLBOARD_TITLE, billboardContent);

        UIElement cropContent = UI.column(5, 0, this.openCrop, this.resizeCrop);
        this.cropSection = new UISection(UIKeys.FORMS_EDITORS_BILLBOARD_CROP, cropContent);

        UIElement uvContent = UI.column(5, 0, UI.row(this.offsetX, this.offsetY), this.rotation, this.shading);
        this.uvSection = new UISection(UIKeys.FORMS_EDITORS_BILLBOARD_UV_SHIFT, uvContent);

        UIElement curveContent = UI.column(5, 0,
            UI.label(UIKeys.FORMS_EDITORS_BILLBOARD_CURVE),
            this.curve,
            UI.label(UIKeys.FORMS_EDITORS_BILLBOARD_CURVE_AXIS),
            this.curveAxis,
            UI.label(UIKeys.FORMS_EDITORS_BILLBOARD_CURVE_SEGMENTS),
            this.curveSegments
        );
        this.curveSection = new UISection(UIKeys.FORMS_EDITORS_BILLBOARD_CURVE_SECTION, curveContent);

        this.options.add(
            this.billboardSection,
            this.cropSection.marginTop(4),
            this.uvSection.marginTop(4),
            this.curveSection.marginTop(4)
        );
    }

    @Override
    public void startEdit(T form)
    {
        super.startEdit(form);

        this.billboard.setValue(form.billboard.get());
        this.linear.setValue(form.linear.get());
        this.mipmap.setValue(form.mipmap.get());

        this.resizeCrop.setValue(form.resizeCrop.get());
        this.color.setColor(form.color.get().getARGBColor());

        this.offsetX.setValue(form.offsetX.get());
        this.offsetY.setValue(form.offsetY.get());
        this.rotation.setValue(form.rotation.get());

        this.shading.setValue(form.shading.get());

        this.pbrNormalIntensity.setValue(form.pbrNormalIntensity.get());
        this.pbrSpecularIntensity.setValue(form.pbrSpecularIntensity.get());

        this.curve.setValue(form.curve.get());
        this.curveAxis.setValue(form.curveAxis.get());
        this.curveSegments.setValue(form.curveSegments.get());
    }
}
