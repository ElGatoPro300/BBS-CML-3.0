package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.models.editor.ModelSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.presets.UIDataContextMenu;
import mchorse.bbs_mod.utils.pose.PoseManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

final class UIModelSettingsGeneral
{
    private final IModelSettingsHost panel;
    private final UIScrollView view;
    private final UIModelBends bends;

    UIModelSettingsGeneral(IModelSettingsHost panel, UIScrollView view)
    {
        this.panel = panel;
        this.view = view;
        this.bends = new UIModelBends(panel);
    }

    void fill(ModelSettings settings)
    {
        double scroll = this.view.scroll.getScroll();
        this.view.removeAll();
        if (settings == null)
        {
            return;
        }
        UIToggle legNudge = new UIToggle(UIKeys.MODELS_PROCEDURAL_LEG_NUDGE, b -> this.panel.change(() -> settings.proceduralLegNudge.set(b.getValue())));
        UIToggle procedural = new UIToggle(UIKeys.MODELS_PROCEDURAL, b ->
        {
            this.panel.change(() -> settings.procedural.set(b.getValue()));
            legNudge.setEnabled(b.getValue());
        });
        procedural.setValue(settings.procedural.get());
        legNudge.setValue(settings.proceduralLegNudge.get());
        legNudge.setEnabled(settings.procedural.get());
        legNudge.tooltip(UIKeys.MODELS_PROCEDURAL_LEG_NUDGE_TOOLTIP);
        UIToggle culling = new UIToggle(UIKeys.MODELS_CULLING, b -> this.panel.change(() -> settings.culling.set(b.getValue())));
        culling.setValue(settings.culling.get());
        UIToggle inherit = new UIToggle(UIKeys.MODELS_INHERIT_BASE, b -> this.panel.change(() -> settings.inheritBase.set(b.getValue())));
        inherit.setValue(settings.inheritBase.get());
        inherit.tooltip(UIKeys.MODELS_INHERIT_BASE_TOOLTIP);
        this.view.add(procedural, legNudge, culling, inherit);
        UIToggle cpu = new UIToggle(UIKeys.MODELS_ON_CPU, b -> this.panel.change(() -> settings.onCpu.set(b.getValue())));
        cpu.setValue(settings.onCpu.get());
        UIToggle walking = new UIToggle(UIKeys.MODELS_PREVIEW_WALKING, b -> this.panel.preview().setWalking(b.getValue()));
        walking.setValue(this.panel.preview().isWalking());
        UIButton texture = new UIButton(UIKeys.FORMS_EDITOR_MODEL_PICK_TEXTURE, b -> this.panel.pickTexture());
        this.view.add(cpu, walking, texture);
        this.text(UIKeys.MODELS_POSE_GROUP, settings.poseGroup.get(), settings.poseGroup::set);
        this.text(UIKeys.MODELS_ANCHOR, settings.anchor.get(), settings.anchor::set);
        UITrackpad uiScale = new UITrackpad(v -> this.panel.change(() -> settings.uiScale.set(v.floatValue())));
        uiScale.setValue(settings.uiScale.get());
        this.view.add(UI.label(UIKeys.FORMS_EDITORS_GENERAL_UI_SCALE), uiScale);
        UITrackpad[] scale = new UITrackpad[3];
        for (int i = 0; i < scale.length; i++)
        {
            int axis = i;
            scale[i] = new UITrackpad(v -> this.panel.change(() -> settings.scale.get().setComponent(axis, v.floatValue())));
            scale[i].setValue(settings.scale.get().get(i));
        }
        this.view.add(UI.label(UIKeys.TRANSFORMS_SCALE), UI.row(scale));
        this.lookAt(settings);
        this.sneaking(settings);

        UISection bends = this.bends.create(settings);

        if (bends != null)
        {
            this.view.add(bends);
        }

        UISection hidden = new UIModelHiddenBones(this.panel).create(settings);

        if (hidden != null)
        {
            this.view.add(hidden);
        }

        this.view.add(new UIButton(IKey.constant("config.json"), b ->
            UIOverlay.addOverlay(this.panel.getContext(), new UIModelConfigOverlay(this.panel, settings), 0.65F, 0.8F)));
        this.view.resize();
        this.view.scroll.setScroll(scroll);
    }

    private void lookAt(ModelSettings settings)
    {
        UIButton bone = new UIButton(() -> settings.head.get().isEmpty() ? UIKeys.GENERAL_NONE.get() : settings.head.get(), b -> this.pickBone(settings.head.get(), group -> settings.head.set(group)));
        UIToggle pitch = new UIToggle(UIKeys.GUN_PROJECTILE_PITCH, b -> this.panel.change(() -> settings.pitch.set(b.getValue())));
        pitch.setValue(settings.pitch.get());
        UITrackpad limit = new UITrackpad(v -> this.panel.change(() -> settings.headLimit.set(v.floatValue())));
        limit.setValue(settings.headLimit.get());
        UISection section = new UISection(UIKeys.CAMERA_PANELS_LOOK_AT, UI.label(UIKeys.MODEL_BLOCKS_ARMOR_HEAD), bone,
            pitch, UI.label(UIKeys.MODELS_HEAD_LIMIT), limit);
        this.view.add(section);
    }

    /** The pose the model takes while it sneaks, picked from the saved poses or pasted from the clipboard. */
    private void sneaking(ModelSettings settings)
    {
        UIButton pick = new UIButton(UIKeys.MODELS_PICK_SNEAKING_POSE, b ->
        {
            String group = settings.poseGroup.get().isEmpty() ? settings.getId() : settings.poseGroup.get();

            this.panel.getContext().setContextMenu(new UIDataContextMenu(PoseManager.INSTANCE, group, () ->
            {
                BaseType data = settings.sneakingPose.toData();

                return data.isMap() ? data.asMap() : new MapType();
            }, data -> this.panel.change(() -> settings.sneakingPose.fromData(data))));
        });

        this.view.add(new UISection(UIKeys.MODELS_SNEAKING_POSE, pick));
    }

    /** Picks one bone of the model, or none, and hands its name over. */
    private void pickBone(String current, Consumer<String> setter)
    {
        List<String> groups = this.panel.preview().model() == null ? new ArrayList<>() : new ArrayList<>(this.panel.preview().model().model.getAllGroupKeys());
        UIListOverlayPanel picker = new UIListOverlayPanel(UIKeys.POSE_CONTEXT_NAME, null);
        String none = UIKeys.GENERAL_NONE.get();

        Collections.sort(groups);
        groups.add(0, none);
        picker.callback(values ->
        {
            this.panel.change(() -> setter.accept(values.get(0).equals(none) ? "" : values.get(0)));
            picker.close();
        });
        picker.addValues(groups);
        picker.setValue(current.isEmpty() ? none : current);
        UIOverlay.addOverlay(this.panel.getContext(), picker);
    }

    private void text(IKey label, String value, Consumer<String> setter)
    {
        UITextbox field = new UITextbox(1000, text -> this.panel.change(() -> setter.accept(text)));
        field.setText(value);
        this.view.add(UI.label(label), field);
    }
}
