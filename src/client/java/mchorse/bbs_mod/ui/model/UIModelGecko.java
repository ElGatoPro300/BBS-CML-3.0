package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.cubic.animation.gecko.config.GeckoAnimationsConfig;
import mchorse.bbs_mod.cubic.animation.gecko.config.GeckoLimbAnimationConfig;
import mchorse.bbs_mod.cubic.animation.gecko.validation.GeckoAnimationValidator;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.models.editor.ModelSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** The Gecko section of the model animations: the procedural motions each bone follows (swing, look, idle, wheel). */
final class UIModelGecko
{
    private static final String[] AXES = {"x", "y", "z"};

    private final IModelSettingsHost panel;
    private final UIButton bone;
    private final UIToggle swinging;
    private final UIToggle swiping;
    private final UIToggle lookX;
    private final UIToggle lookY;
    private final UIToggle idle;
    private final UIToggle invert;
    private final UIToggle wheel;
    private final UICirculate wheelAxis;
    private final UITrackpad wheelSpeed;
    private ModelSettings settings;
    private GeckoAnimationsConfig config;
    private String selected = "";

    UIModelGecko(IModelSettingsHost panel)
    {
        this.panel = panel;
        this.bone = new UIButton(() -> UIKeys.MODELS_LOOK_AT_SELECTED_BONE.get() + ": " + (this.selected.isEmpty() ? UIKeys.GENERAL_NONE.get() : this.selected), b -> this.pickBone());
        this.bone.tooltip(UIKeys.MODELS_LOOK_AT_SELECTED_BONE_TOOLTIP);
        this.swinging = this.toggle(UIKeys.MODELS_LOOK_AT_SWINGING, UIKeys.MODELS_LOOK_AT_SWINGING_TOOLTIP, (limb, v) -> limb.swinging = v);
        this.swiping = this.toggle(UIKeys.MODELS_LOOK_AT_SWIPING, UIKeys.MODELS_LOOK_AT_SWIPING_TOOLTIP, (limb, v) -> limb.swiping = v);
        this.lookX = this.toggle(UIKeys.MODELS_LOOK_AT_LOOK_X, UIKeys.MODELS_LOOK_AT_LOOK_X_TOOLTIP, (limb, v) -> limb.lookX = v);
        this.lookY = this.toggle(UIKeys.MODELS_LOOK_AT_LOOK_Y, UIKeys.MODELS_LOOK_AT_LOOK_Y_TOOLTIP, (limb, v) -> limb.lookY = v);
        this.idle = this.toggle(UIKeys.MODELS_LOOK_AT_IDLE, UIKeys.MODELS_LOOK_AT_IDLE_TOOLTIP, (limb, v) -> limb.idle = v);
        this.invert = this.toggle(UIKeys.MODELS_LOOK_AT_INVERT, UIKeys.MODELS_LOOK_AT_INVERT_TOOLTIP, (limb, v) -> limb.invert = v);
        this.wheel = this.toggle(UIKeys.MODELS_LOOK_AT_WHEEL, UIKeys.MODELS_LOOK_AT_WHEEL_TOOLTIP, (limb, v) -> limb.wheel = v);
        this.wheelAxis = new UICirculate(b -> this.edit(limb -> limb.wheelAxis = AXES[b.getValue()]));
        this.wheelAxis.addLabel(UIKeys.MODELS_LOOK_AT_AXIS_X);
        this.wheelAxis.addLabel(UIKeys.MODELS_LOOK_AT_AXIS_Y);
        this.wheelAxis.addLabel(UIKeys.MODELS_LOOK_AT_AXIS_Z);
        this.wheelAxis.tooltip(UIKeys.MODELS_LOOK_AT_WHEEL_AXIS_TOOLTIP);
        this.wheelSpeed = new UITrackpad(v -> this.edit(limb -> limb.wheelSpeed = v.floatValue()));
        this.wheelSpeed.limit(0D, GeckoAnimationValidator.MAX_WHEEL_SPEED).values(0.1D, 0.05D, 0.25D);
        this.wheelSpeed.tooltip(UIKeys.MODELS_LOOK_AT_WHEEL_SPEED_TOOLTIP);
    }

    UISection create(ModelSettings settings)
    {
        this.config = settings.actions.get().geckoAnimations;

        UIToggle enabled = new UIToggle(UIKeys.MODELS_LOOK_AT_GECKO_ANIMATIONS, b -> this.panel.change(() -> this.config.enabled = b.getValue()));
        UITrackpad transition = new UITrackpad(v -> this.panel.change(() -> this.config.transitionSpeed = v.floatValue()));
        UITrackpad previewWheel = new UITrackpad(v -> this.panel.change(() -> this.config.previewWheelSpeed = v.floatValue()));

        enabled.tooltip(UIKeys.MODELS_LOOK_AT_GECKO_ENABLED_TOOLTIP);
        enabled.setValue(this.config.enabled);
        transition.limit(0.01D, 1D).values(0.01D, 0.005D, 0.05D);
        transition.tooltip(UIKeys.MODELS_LOOK_AT_TRANSITION_SPEED_TOOLTIP);
        transition.setValue(this.config.transitionSpeed);
        previewWheel.limit(0D, GeckoAnimationValidator.MAX_PREVIEW_WHEEL_SPEED).values(0.1D, 0.05D, 0.25D);
        previewWheel.tooltip(UIKeys.MODELS_LOOK_AT_PREVIEW_WHEEL_SPEED_TOOLTIP);
        previewWheel.setValue(this.config.previewWheelSpeed);
        /* An undo makes the section again, and the same bone stays picked */
        if (this.settings != settings)
        {
            this.selected = "";
        }

        this.settings = settings;
        this.refreshLimb();

        return new UISection(UIKeys.MODELS_LOOK_AT_GECKO_ANIMATIONS, enabled,
            UI.label(UIKeys.MODELS_LOOK_AT_TRANSITION_SPEED), transition,
            UI.label(UIKeys.MODELS_LOOK_AT_PREVIEW_WHEEL_SPEED), previewWheel,
            this.bone, this.swinging, this.swiping, this.lookX, this.lookY, this.idle, this.invert, this.wheel,
            UI.label(UIKeys.MODELS_LOOK_AT_WHEEL_AXIS), this.wheelAxis,
            UI.label(UIKeys.MODELS_LOOK_AT_WHEEL_SPEED), this.wheelSpeed);
    }

    private UIToggle toggle(IKey label, IKey tooltip, BiConsumer<GeckoLimbAnimationConfig, Boolean> setter)
    {
        UIToggle toggle = new UIToggle(label, b -> this.edit(limb -> setter.accept(limb, b.getValue())));

        toggle.tooltip(tooltip);

        return toggle;
    }

    /** Changes the limb of the selected bone, which is made the first time one of its options is touched. */
    private void edit(Consumer<GeckoLimbAnimationConfig> change)
    {
        if (this.config == null || this.selected.isEmpty())
        {
            return;
        }

        this.panel.change(() -> change.accept(this.config.limbs.computeIfAbsent(this.selected, key -> new GeckoLimbAnimationConfig())));
    }

    private void pickBone()
    {
        List<String> groups = this.panel.preview().model() == null ? List.of() : new ArrayList<>(this.panel.preview().model().model.getAllGroupKeys());
        UIListOverlayPanel picker = new UIListOverlayPanel(UIKeys.POSE_CONTEXT_NAME, null);

        picker.callback(values ->
        {
            this.selected = values.get(0);
            this.refreshLimb();
            picker.close();
        });
        picker.addValues(groups);
        picker.list.list.sort();
        picker.setValue(this.selected);
        UIOverlay.addOverlay(this.panel.getContext(), picker);
    }

    private void refreshLimb()
    {
        GeckoLimbAnimationConfig limb = this.config == null ? null : this.config.limbs.get(this.selected);
        GeckoLimbAnimationConfig shown = limb == null ? new GeckoLimbAnimationConfig() : limb;
        boolean enabled = !this.selected.isEmpty();

        this.swinging.setValue(shown.swinging);
        this.swiping.setValue(shown.swiping);
        this.lookX.setValue(shown.lookX);
        this.lookY.setValue(shown.lookY);
        this.idle.setValue(shown.idle);
        this.invert.setValue(shown.invert);
        this.wheel.setValue(shown.wheel);
        this.wheelAxis.setValue(Math.max(0, List.of(AXES).indexOf(shown.wheelAxis)));
        this.wheelSpeed.setValue(shown.wheelSpeed);

        for (UIToggle toggle : new UIToggle[]{this.swinging, this.swiping, this.lookX, this.lookY, this.idle, this.invert, this.wheel})
        {
            toggle.setEnabled(enabled);
        }

        this.wheelAxis.setEnabled(enabled);
        this.wheelSpeed.setEnabled(enabled);
    }
}
