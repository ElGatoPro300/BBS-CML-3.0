package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.effects.color.ui.UIColorEffectsEditor;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIModelMaterials;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIModelOutlineOptions;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIModelPoseEditor;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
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

    public UISection poseSection;
    public UIModelPoseEditor poseEditor;

    public UISection colorSection;
    public UIColor color;
    public UIToggle armorOpacity;
    public UIColorEffectsEditor colorEffects;

    public UISection outlineSection;
    public UIModelOutlineOptions outlineOptions;

    public UISection shapeKeysSection;
    public UIShapeKeys shapeKeys;
    private final UIModelMaterials materials = new UIModelMaterials();

    public UIModelFormPanel(UIForm editor)
    {
        super(editor);

        /* Section 1: Model & Texture */
        this.pickModel = new UIButton(UIKeys.FORMS_EDITOR_MODEL_PICK_MODEL, (b) ->
        {
            UIListOverlayPanel list = new UIListOverlayPanel(UIKeys.FORMS_EDITOR_MODEL_MODELS, (l) ->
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

            list.addValues(BBSModClient.getModels().getAvailableKeys());
            list.list.list.sort();
            list.setValue(this.form.model.get());

            UIOverlay.addOverlay(this.getContext(), list);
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

        UIElement modelContent = UI.column(5, 0, this.pickModel, this.pick);
        this.modelSection = new UISection(UIKeys.FORMS_EDITORS_MODEL_TITLE, modelContent);

        /* Section 2: Pose Editor */
        this.poseEditor = new UIModelPoseEditor();
        this.poseSection = new UISection(UIKeys.FORMS_EDITORS_MODEL_POSE, this.poseEditor);

        /* Section 3: Colors & Lighting */
        this.color = new UIColor((c) -> this.form.color.set(new Color().set(c))).withAlpha();
        this.color.direction(Direction.LEFT);
        this.colorEffects = new UIColorEffectsEditor(value -> this.form.colorEffects.set(value));
        this.armorOpacity = new UIToggle(UIKeys.FORMS_EDITORS_MODEL_ARMOR_OPACITY, (b) -> this.form.armorOpacity.set(b.getValue()));
        this.armorOpacity.tooltip(UIKeys.FORMS_EDITORS_MODEL_ARMOR_OPACITY_TOOLTIP);
        this.colorSection = new UISection(UIKeys.FORMS_EDITORS_MODEL_COLORS, this.color, this.armorOpacity);

        /* Section 4: Outline */
        this.outlineOptions = new UIModelOutlineOptions();
        this.outlineSection = new UISection(UIKeys.MODEL_OUTLINE_TITLE, this.outlineOptions);

        /* Section 5: Shape Keys */
        this.shapeKeys = new UIShapeKeys();
        this.shapeKeysSection = new UISection(UIKeys.SHAPE_KEYS_TITLE, this.shapeKeys);

        this.options.add(
            this.modelSection,
            new UISection(UIKeys.MODEL_MATERIALS, this.materials).marginTop(4),
            this.poseSection.marginTop(4),
            this.colorSection.marginTop(4),
            this.outlineSection.marginTop(4)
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
        this.outlineOptions.setForm(form);
        this.colorEffects.setValue(form.colorEffects.get());
        this.colorEffects.removeFromParent();

        this.colorSection.addFields(this.colorEffects);

        ModelInstance model = ModelFormRenderer.getModel(this.form);

        this.materials.setForm(form, model);

        this.poseEditor.setValuePose(form.pose);
        this.poseEditor.setPose(form.pose.get(), model == null ? this.form.model.get() : model.poseGroup);
        this.poseEditor.fillGroups(model == null ? null : model.model, model == null ? null : model.flippedParts, true, model == null ? null : model.getEffectiveDisabledBones());
        this.color.setColor(form.color.get().getARGBColor());
        this.armorOpacity.setValue(form.armorOpacity.get());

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
