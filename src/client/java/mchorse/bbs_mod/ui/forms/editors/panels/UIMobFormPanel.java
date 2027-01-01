package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.platform.Ids;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIMobAnimationControls;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIMobExtrasSection;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIModelPoseEditor;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextarea;
import mchorse.bbs_mod.ui.framework.elements.input.text.utils.TextLine;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class UIMobFormPanel extends UIFormPanel<MobForm>
{
    private static List<String> mobIDs;

    public UIButton pick;
    public UIToggle slim;
    public UIColor color;
    public UISearchList<String> mobID;
    public UITextarea<TextLine> mobNBT;

    public final UIModelPoseEditor poseEditor;
    public final UIMobAnimationControls animationControls = new UIMobAnimationControls();
    public final UIMobExtrasSection extrasSection = new UIMobExtrasSection();
    public UITrackpad pbrNormalIntensity;
    public UITrackpad pbrSpecularIntensity;

    public UISection mobSection;
    public UISection nbtSection;
    public UISection colorSection;

    static
    {
        mobIDs = new ArrayList<>();

        for (ResourceKey<EntityType<?>> key : BuiltInRegistries.ENTITY_TYPE.registryKeySet())
        {
            mobIDs.add(Ids.of(key).toString());
        }

        mobIDs.sort(Comparator.comparing((a) -> a));
    }

    public UIMobFormPanel(UIForm editor)
    {
        super(editor);

        this.pick = new UIButton(UIKeys.FORMS_EDITOR_MODEL_PICK_TEXTURE, (b) ->
        {
            Link explicit = this.form.texture.get();
            Link fallback = explicit == null && FormUtilsClient.getRenderer(this.form) instanceof MobFormRenderer renderer
                ? renderer.getDefaultTexture()
                : null;
            Link initial = explicit != null ? explicit : fallback;

            UITexturePicker.open(this.getContext(), initial, (l) ->
            {
                if (this.form.texture.get() == null && fallback != null && fallback.equals(l))
                {
                    return;
                }

                this.form.texture.set(l);
            });
        });
        this.slim = new UIToggle(UIKeys.FORMS_EDITOR_SLIM, (b) ->
        {
            this.form.slim.set(b.getValue());
        });
        this.slim.tooltip(UIKeys.FORMS_EDITOR_SLIM_TOOLTIP);

        this.color = new UIColor((c) -> this.form.color.set(Color.rgba(c))).withAlpha();

        this.mobID = new UISearchList<>(new UIStringList((l) -> this.changeMob(l.get(0))));
        this.mobID.list.background().add(mobIDs);
        this.mobID.h(20 + 16 * 8);

        this.mobNBT = new UITextarea<>((t) -> this.form.mobNBT.set(t));
        this.mobNBT.background().h(160);
        this.mobNBT.wrap();

        this.pbrNormalIntensity = new UITrackpad((value) -> this.form.pbrNormalIntensity.set(value.floatValue())).limit(0, 4);
        this.pbrSpecularIntensity = new UITrackpad((value) -> this.form.pbrSpecularIntensity.set(value.floatValue())).limit(0, 4);

        UIElement mobContent = UI.column(5, 0, this.pick, this.slim, this.mobID,
            UI.label(UIKeys.MODEL_MATERIAL_NORMAL), this.pbrNormalIntensity, UI.label(UIKeys.MODEL_MATERIAL_SPECULAR), this.pbrSpecularIntensity);
        this.mobSection = new UISection(UIKeys.FORMS_EDITORS_MOB_TITLE, mobContent);
        this.nbtSection = new UISection(UIKeys.FORMS_EDITORS_ITEM_PICKER_ITEM_NBT, this.mobNBT);
        this.colorSection = new UISection(UIKeys.FORMS_EDITORS_MODEL_COLORS, this.color);

        this.poseEditor = new UIModelPoseEditor();
        this.poseEditor.onBonePicked((bone) -> this.editor.selectBone(bone, this));
        this.poseEditor.lighting.setVisible(false);

        /* The creature, then its pose and its colours, then the rest */
        this.options.add(
            this.mobSection,
            new UISection(UIKeys.FORMS_EDITORS_MODEL_POSE, this.poseEditor).marginTop(4),
            this.colorSection.marginTop(4),
            new UISection(UIKeys.FORMS_EDITORS_MOB_EXTRAS, this.extrasSection).marginTop(4),
            this.nbtSection.marginTop(4),
            new UISection(UIKeys.FORMS_EDITORS_ACTIONS_ANIMATIONS, this.animationControls).marginTop(4)
        );
    }

    private void changeMob(String id)
    {
        this.form.mobID.set(id);
        this.refreshPose();
    }

    private void refreshPose()
    {
        this.animationControls.setForm(this.form);
        this.poseEditor.setValuePose(this.form.pose);
        this.poseEditor.setPreviewForm(this.form);
        this.poseEditor.setPose(this.form.pose.get(), this.form.mobID.get());
        this.poseEditor.fillGroupsTree(FormUtilsClient.getRenderer(this.form).getBones(), true);
        /* The colour of a bone is drawn (a mob is drawn bone by bone for it); its lighting is not */
        this.poseEditor.lighting.setVisible(false);
    }

    @Override
    public void pickBone(String bone)
    {
        super.pickBone(bone);

        if (bone != null && !bone.isEmpty())
        {
            this.poseEditor.selectBone(bone);
        }
    }

    @Override
    public void startEdit(MobForm form)
    {
        super.startEdit(form);

        this.refreshPose();
        this.extrasSection.setForm(form);
        this.slim.setValue(this.form.slim.get());
        this.color.setColor(this.form.color.get().getARGBColor());
        this.pbrNormalIntensity.setValue(this.form.pbrNormalIntensity.get());
        this.pbrSpecularIntensity.setValue(this.form.pbrSpecularIntensity.get());
        this.mobID.list.setCurrentScroll(this.form.mobID.get());
        this.mobNBT.setText(this.form.mobNBT.get());
    }
}
