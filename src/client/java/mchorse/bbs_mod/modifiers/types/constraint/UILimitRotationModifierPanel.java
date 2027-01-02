package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.LimitRotationMigration;
import mchorse.bbs_mod.modifiers.constraint.LimitRotationModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierStackEditor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.ModelConstraintsManager;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** The inspector of Limit Rotation: the switch and the two angles of each axis, and the limits that the model brings. */
public class UILimitRotationModifierPanel extends UIModifierPanel
{
    private static final List<IKey> NAMES = List.of(UIKeys.GENERAL_X, UIKeys.GENERAL_Y, UIKeys.GENERAL_Z);
    private static final List<String> AXES = List.of("x", "y", "z");
    private static final int[] COLORS = {Colors.RED, Colors.GREEN, Colors.BLUE};

    private final List<Axis> axes = new ArrayList<>();
    private final UIToggle closest;
    private final UIButton presets;
    /** The bones of a mob are posed by the game, which has no angles to limit. */
    private final UIText problem = new UIText();

    private LimitRotationModifier limits;
    /** The model whose limits the button offers. */
    private ModelForm model;

    /** What is seen of an axis. */
    private record Axis(UIToggle limit, UITrackpad min, UITrackpad max, UIElement angles)
    {}

    public UILimitRotationModifierPanel()
    {
        for (int i = 0; i < 3; i++)
        {
            int axis = i;
            UIToggle limit = this.keyedToggle(
                LimitRotationModifier.class, UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_LIMIT.format(NAMES.get(i)), "limit_" + AXES.get(i), (limits, value) -> limits.limits.get(axis).set(value)
            );
            UITrackpad min = this.angle(axis, "min_", UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_MIN, (limits) -> limits.mins.get(axis));
            UITrackpad max = this.angle(axis, "max_", UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_MAX, (limits) -> limits.maxs.get(axis));

            limit.tooltip(ConstraintLabels.limitTip("limit"));
            this.axes.add(new Axis(limit, min, max, UI.row(min, max)));
        }

        this.closest = new UIToggle(ConstraintLabels.limit("closest"), (b) ->
        {
            if (this.limits != null)
            {
                this.limits.closest.set(b.getValue());
            }
        });
        this.closest.tooltip(ConstraintLabels.limitTip("closest"));
        this.presets = new UIButton(ConstraintLabels.limit("presets"), (b) -> this.openPresets());
        this.presets.tooltip(ConstraintLabels.limitTip("presets"));
        this.problem.text(ConstraintLabels.limit("only_models"));
        this.problem.color(Colors.ORANGE, true);

        this.mountLayout();
        this.enabled.tooltip(ConstraintLabels.common("tip.enabled"));
        this.envelope.tooltip(ConstraintLabels.common("tip.influence"));
    }

    private UITrackpad angle(int axis, String prefix, IKey label, Function<LimitRotationModifier, ValueFloat> value)
    {
        UITrackpad trackpad = this.keyedFloat(LimitRotationModifier.class, prefix + AXES.get(axis), (limits, v) -> value.apply(limits).set(v));

        trackpad.limit(-180D, 180D).degrees();
        trackpad.textbox.setColor(COLORS[axis]);
        trackpad.tooltip(label.format(NAMES.get(axis)));

        return trackpad;
    }

    @Override
    protected void addTypeControls()
    {
        UIElement rows = UI.column();

        for (Axis axis : this.axes)
        {
            rows.add(axis.limit(), axis.angles());
        }

        rows.add(this.closest, this.presets, this.problem);
        this.addTypeControl(UIModifierSections.section("limit_rotation.limits", UIKeys.FORMS_EDITORS_MODEL_CONSTRAINTS_LIMITS, true, rows));
    }

    @Override
    protected IKey envelopeLabel()
    {
        return ConstraintLabels.common("influence");
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.limits = modifier instanceof LimitRotationModifier value ? value : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.limits == null)
        {
            return;
        }

        for (int i = 0; i < 3; i++)
        {
            Axis axis = this.axes.get(i);
            boolean limited = this.limits.limits.get(i).get();
            float min = this.limits.mins.get(i).get();
            float max = this.limits.maxs.get(i).get();

            axis.limit().setValue(this.animatableSink == null ? limited : this.animatableSink.readBoolean("limit_" + AXES.get(i), limited));
            axis.min().setValue(this.animatableSink == null ? min : this.animatableSink.readFloat("min_" + AXES.get(i), min));
            axis.max().setValue(this.animatableSink == null ? max : this.animatableSink.readFloat("max_" + AXES.get(i), max));
        }

        this.closest.setValue(this.limits.closest.get());
        this.findModel();
    }

    @Override
    protected void onLimbSelectionChanged()
    {
        this.findModel();
    }

    /** The button is there only when the model has limits saved with it. */
    private void findModel()
    {
        Form form = this.selectedLimbForm();

        this.model = (form == null ? this.form : form) instanceof ModelForm model ? model : null;

        /* They are bones of that model, and the constraint names them from the form that has it */
        boolean shown = this.model != null && this.selectedLimbPrefix().isEmpty() && !this.getSaved().isEmpty();
        boolean useless = this.model == null && !FormUtilsClient.getBones(form == null ? this.form : form).isEmpty();

        if (shown != this.presets.isVisible() || useless != this.problem.isVisible())
        {
            this.presets.setVisible(shown);
            this.problem.setVisible(useless);
            this.relayoutInspector();
        }
    }

    private MapType getSaved()
    {
        String group = this.model.model.get();

        return group == null || group.isEmpty() ? new MapType() : ModelConstraintsManager.INSTANCE.getData(group);
    }

    private void openPresets()
    {
        MapType saved = this.getSaved();

        this.getContext().replaceContextMenu((menu) ->
        {
            for (String name : saved.keys())
            {
                menu.action(Icons.LOCKED, IKey.constant(name), () -> this.applyPreset(saved.getMap(name)));
            }
        });
    }

    /** This constraint takes the first limits of a preset and its bones; when some bones have other ones, there is another constraint for them. */
    private void applyPreset(MapType preset)
    {
        List<LimitRotationModifier> loaded = LimitRotationMigration.fromPreset(preset);
        ModifierStackEditor editor = this.stackEditor;
        LimitRotationModifier limits = this.limits;

        if (limits == null || editor == null || loaded.isEmpty())
        {
            return;
        }

        editor.write(() ->
        {
            LimitRotationModifier first = loaded.get(0);

            limits.targetFilter.targets.set(first.targetFilter.targets.get());

            for (int i = 0; i < 3; i++)
            {
                limits.limits.get(i).set(first.limits.get(i).get());
                limits.mins.get(i).set(first.mins.get(i).get());
                limits.maxs.get(i).set(first.maxs.get(i).get());
            }

            if (limits.getParent() instanceof ModifierStack stack)
            {
                int index = stack.getAllTyped().indexOf(limits);

                for (int i = 1; i < loaded.size(); i++)
                {
                    loaded.get(i).group.set(limits.group.get());
                    loaded.get(i).closest.set(limits.closest.get());
                    stack.addModifier(index + i, loaded.get(i));
                }
            }
        });
        editor.show(limits);
    }
}
