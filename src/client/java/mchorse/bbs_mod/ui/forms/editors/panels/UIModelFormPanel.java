package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.shape.ShapeSpec;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIModelMaterials;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIModelPoseEditor;
import mchorse.bbs_mod.ui.forms.editors.utils.UIModelOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.shapes.UIShapeKeys;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Color;

import java.util.Set;

public class UIModelFormPanel extends UIFormPanel<ModelForm>
{
    public UISection modelSection;
    public UIButton pickModel;
    public UIButton pick;

    private final UITrackpad roundSize;
    private final UITrackpad roundSegments;

    public UISection poseSection;
    public UIModelPoseEditor poseEditor;

    public UISection colorSection;
    public UIColor color;
    public UIToggle armorOpacity;


    public UISection shapeKeysSection;
    public UIShapeKeys shapeKeys;
    private final UIModelMaterials materials = new UIModelMaterials();

    public UIModelFormPanel(UIForm editor)
    {
        super(editor);

        /* Section 1: Model & Texture */
        this.pickModel = new UIButton(UIKeys.FORMS_EDITOR_MODEL_PICK_MODEL, (b) ->
        {
            UIModelOverlayPanel.open(this.getContext(), this.form.model.get(), (l) ->
            {
                this.form.model.set(l);

                if (Window.isCtrlPressed())
                {
                    ModelInstance model = ModelFormRenderer.getModel(this.form);

                    if (model != null)
                    {
                        this.form.texture.set(model.texture);
                    }
                }

                this.editor.startEdit(this.form);
            });
        });

        this.pick = new UIButton(UIKeys.FORMS_EDITOR_MODEL_PICK_TEXTURE, (b) ->
        {
            Link link = this.form.texture.get();
            ModelInstance model = ModelFormRenderer.getModel(this.form);

            if (model != null && link == null)
            {
                link = model.texture;
            }

            UITexturePicker picker = UITexturePicker.open(this.getContext(), link, (l) -> this.form.texture.set(l));

            if (picker != null)
            {
                picker.previewModel(this.form.model.get());
            }
        });

        this.roundSize = new UITrackpad((v) -> this.form.roundSize.set(v.floatValue())).limit(0D, ShapeSpec.MAX_ROUND).increment(0.25D);
        this.roundSize.tooltip(UIKeys.FORMS_EDITORS_MODEL_ROUND_SIZE_TOOLTIP);
        this.roundSegments = new UITrackpad((v) -> this.form.roundSegments.set(v.intValue())).limit(1D, ShapeSpec.MAX_SEGMENTS, true);
        this.roundSegments.tooltip(UIKeys.FORMS_EDITORS_MODEL_ROUND_SEGMENTS_TOOLTIP);

        UIElement modelContent = UI.column(
            5, 0, this.pickModel, this.pick, UI.labelRow(UIKeys.FORMS_EDITORS_MODEL_ROUND_SIZE, this.roundSize), UI.labelRow(UIKeys.FORMS_EDITORS_MODEL_ROUND_SEGMENTS, this.roundSegments)
        );
        this.modelSection = new UISection(UIKeys.FORMS_EDITORS_MODEL_TITLE, modelContent);

        /* Section 2: Pose Editor */
        this.poseEditor = new UIModelPoseEditor();
        this.poseSection = new UISection(UIKeys.FORMS_EDITORS_MODEL_POSE, this.poseEditor);

        /* Section 3: Colors & Lighting */
        this.color = new UIColor((c) -> this.form.color.set(new Color().set(c))).withAlpha();
        this.color.direction(Direction.LEFT);
        this.armorOpacity = new UIToggle(UIKeys.FORMS_EDITORS_MODEL_ARMOR_OPACITY, (b) -> this.form.armorOpacity.set(b.getValue()));
        this.armorOpacity.tooltip(UIKeys.FORMS_EDITORS_MODEL_ARMOR_OPACITY_TOOLTIP);
        this.colorSection = new UISection(UIKeys.FORMS_EDITORS_MODEL_COLORS, this.color, this.armorOpacity);

        /* Section 4: Shape Keys */
        this.shapeKeys = new UIShapeKeys();
        this.shapeKeysSection = new UISection(UIKeys.SHAPE_KEYS_TITLE, this.shapeKeys);

        this.options.add(
            this.modelSection,
            new UISection(UIKeys.MODEL_MATERIALS, this.materials).marginTop(4),
            this.poseSection.marginTop(4),
            this.colorSection.marginTop(4)
        );
    }

    private void pickGroup(String group)
    {
        this.poseEditor.selectBone(group);
    }

    @Override
    public void startEdit(ModelForm form)
    {
        super.startEdit(form);
        ModelInstance model = ModelFormRenderer.getModel(this.form);

        this.materials.setForm(form, model);

        this.poseEditor.setValuePose(form.pose);
        this.poseEditor.setPreviewForm(form);
        this.poseEditor.setPose(form.pose.get(), model == null ? this.form.model.get() : model.poseGroup);
        this.poseEditor.fillGroups(model == null ? null : model.model, model == null ? null : model.flippedParts, true, model == null ? null : model.getEffectiveDisabledBones());
        this.color.setColor(form.color.get().getARGBColor());
        this.armorOpacity.setValue(form.armorOpacity.get());
        this.roundSize.setValue(form.roundSize.get());
        this.roundSegments.setValue(form.roundSegments.get());

        this.shapeKeysSection.removeFromParent();

        if (model != null)
        {
            Set<String> modelShapeKeys = model.model.getShapeKeys();

            if (!modelShapeKeys.isEmpty())
            {
                this.options.add(this.shapeKeysSection.marginTop(4));
                this.shapeKeys.setShapeKeys(model.poseGroup, modelShapeKeys, this.form.shapeKeys.get());
            }
        }

        this.options.resize();
    }

    @Override
    public void pickBone(String bone)
    {
        super.pickBone(bone);

        this.pickGroup(bone);
    }
}
