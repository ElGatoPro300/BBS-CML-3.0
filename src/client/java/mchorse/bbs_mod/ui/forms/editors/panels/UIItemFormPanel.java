package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIItemComponentsSection;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIItemStack;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.render.model.json.ModelTransformationMode;

public class UIItemFormPanel extends UIFormPanel<ItemForm>
{
    public UIColor color;
    public UIToggle emitLight;
    public UITrackpad lightIntensity;
    public UIButton modelTransform;
    public UIItemStack itemStackEditor;
    public UICirculate glint;
    public UIToggle using;
    public UITrackpad useProgress;
    public UITrackpad customModelData;
    public UIItemComponentsSection componentsEditor;

    public UISection colorSection;
    public UISection itemSection;
    public UISection stateSection;
    public UISection componentsSection;

    public UIItemFormPanel(UIForm editor)
    {
        super(editor);

        this.color = new UIColor((c) -> this.form.color.set(Color.rgba(c))).withAlpha();
        this.emitLight = new UIToggle(UIKeys.FORMS_EDITORS_STRUCTURE_LIGHT, (t) -> this.form.emitLight.set(t.getValue()));
        this.lightIntensity = new UITrackpad((v) -> this.form.lightIntensity.set(v.intValue())).limit(0, 15, true);

        this.modelTransform = new UIButton(IKey.EMPTY, (b) ->
        {
            this.getContext().replaceContextMenu((menu) ->
            {
                for (ModelTransformationMode value : ModelTransformationMode.values())
                {
                    IKey label = labelForTransform(value);

                    if (this.form.modelTransform.get() == value)
                    {
                        menu.action(Icons.LINE, label, true, () -> {});
                    }
                    else
                    {
                        menu.action(Icons.LINE, label, () -> this.setModelTransform(value));
                    }
                }
            });
        });

        this.itemStackEditor = new UIItemStack((itemStack) ->
        {
            this.form.stack.set(itemStack.copy());
            this.componentsEditor.setStack(itemStack);
        });

        this.glint = new UICirculate((b) -> this.form.glint.set(b.getValue()));
        this.glint.addLabel(UIKeys.FORMS_EDITORS_ITEM_GLINT_AUTO);
        this.glint.addLabel(UIKeys.FORMS_EDITORS_ITEM_GLINT_ON);
        this.glint.addLabel(UIKeys.FORMS_EDITORS_ITEM_GLINT_OFF);

        this.using = new UIToggle(UIKeys.FORMS_EDITORS_ITEM_USING, (t) -> this.form.using.set(t.getValue()));
        this.useProgress = new UITrackpad((v) -> this.form.useProgress.set(v.floatValue())).limit(0, 1).increment(0.05D);
        this.customModelData = new UITrackpad((v) -> this.form.customModelData.set(v.intValue())).limit(-1, Integer.MAX_VALUE, true);

        this.componentsEditor = new UIItemComponentsSection((updated) ->
        {
            this.form.stack.set(updated.copy());
            this.itemStackEditor.setStack(updated);
        });

        this.colorSection = new UISection(
            UIKeys.FORMS_EDITORS_MODEL_COLORS,
            this.color,
            this.emitLight.marginTop(8),
            UI.label(UIKeys.FORMS_EDITORS_STRUCTURE_LIGHT_INTENSITY_LABEL).marginTop(4),
            this.lightIntensity.marginTop(2)
        );

        UIElement itemContent = UI.column(5, 0,
            UI.label(UIKeys.FORMS_EDITORS_TRANSFORMS),
            this.modelTransform,
            this.itemStackEditor,
            UI.label(UIKeys.FORMS_EDITORS_ITEM_GLINT).marginTop(4),
            this.glint
        );
        this.itemSection = new UISection(UIKeys.FORMS_EDITORS_ITEM_TITLE, itemContent);

        this.stateSection = new UISection(
            UIKeys.FORMS_EDITORS_ITEM_STATE_SECTION,
            this.using,
            UI.label(UIKeys.FORMS_EDITORS_ITEM_USE_PROGRESS).marginTop(6),
            this.useProgress.marginTop(2),
            UI.label(UIKeys.FORMS_EDITORS_ITEM_CUSTOM_MODEL_DATA).marginTop(6),
            this.customModelData.marginTop(2)
        );

        this.componentsSection = new UISection(UIKeys.FORMS_EDITORS_ITEM_COMPONENTS_SECTION, this.componentsEditor);

        this.options.add(
            this.colorSection,
            this.itemSection.marginTop(4),
            this.stateSection.marginTop(4),
            this.componentsSection.marginTop(4)
        );
    }

    private static IKey labelForTransform(ModelTransformationMode mode)
    {
        return switch (mode)
        {
            case THIRD_PERSON_LEFT_HAND -> UIKeys.FORMS_EDITORS_ITEM_TRANSFORM_THIRD_PERSON_LEFT_HAND;
            case THIRD_PERSON_RIGHT_HAND -> UIKeys.FORMS_EDITORS_ITEM_TRANSFORM_THIRD_PERSON_RIGHT_HAND;
            case FIRST_PERSON_LEFT_HAND -> UIKeys.FORMS_EDITORS_ITEM_TRANSFORM_FIRST_PERSON_LEFT_HAND;
            case FIRST_PERSON_RIGHT_HAND -> UIKeys.FORMS_EDITORS_ITEM_TRANSFORM_FIRST_PERSON_RIGHT_HAND;
            case HEAD -> UIKeys.FORMS_EDITORS_ITEM_TRANSFORM_HEAD;
            case GUI -> UIKeys.FORMS_EDITORS_ITEM_TRANSFORM_GUI;
            case GROUND -> UIKeys.FORMS_EDITORS_ITEM_TRANSFORM_GROUND;
            case FIXED -> UIKeys.FORMS_EDITORS_ITEM_TRANSFORM_FIXED;
            default -> UIKeys.FORMS_EDITORS_ITEM_TRANSFORM_NONE;
        };
    }

    private void setModelTransform(ModelTransformationMode value)
    {
        this.form.modelTransform.set(value);
        this.modelTransform.label = labelForTransform(value);
    }

    @Override
    public void startEdit(ItemForm form)
    {
        super.startEdit(form);

        this.color.setColor(form.color.get().getARGBColor());
        this.emitLight.setValue(form.emitLight.get());
        this.lightIntensity.setValue(form.lightIntensity.get());
        this.modelTransform.label = labelForTransform(form.modelTransform.get());
        this.itemStackEditor.setStack(form.stack.get());
        this.glint.setValue(form.glint.get());
        this.using.setValue(form.using.get());
        this.useProgress.setValue(form.useProgress.get());
        this.customModelData.setValue(form.customModelData.get());
        this.componentsEditor.setStack(form.stack.get());
    }
}
