package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyKind;
import mchorse.bbs_mod.modifiers.constraint.CopyLocationModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyScaleModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierAxisFields;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** The inspector of Copy Location, Copy Rotation and Copy Scale: from what, which axes of it, and what is done with its own. */
public class UICopyModifierPanel extends UIConstraintPanel<UIMemberTarget>
{
    private static final List<String> AXES = List.of("X", "Y", "Z");
    private static final int AXES_WIDTH = 110;

    private final CopyKind kind;
    private final UICirculate targetSpace;
    private final UICirculate ownSpace;
    private final UICirculate mix;
    private final List<Flag> flags = new ArrayList<>();
    private final UIElement axes;
    private final UIElement inverted;
    private final UIToggle even;
    private final UITrackpad offsetX;
    private final UITrackpad offsetY;
    private final UITrackpad offsetZ;
    private final UIButton keep;
    private final UITrackpad along;
    private final UIElement alongRow;

    private CopyModifier copy;

    /** A switch and the value it shows. */
    private record Flag(UIToggle toggle, Function<CopyModifier, ValueBoolean> value)
    {}

    public UICopyModifierPanel(CopyKind kind)
    {
        super(UIMemberTarget::new);

        this.kind = kind;
        this.targetSpace = this.space("target_space", (copy) -> copy.targetLocal);
        this.ownSpace = this.space("own_space", (copy) -> copy.ownLocal);

        this.mix = new UICirculate((b) -> this.edit((copy) -> copy.mix.set(this.kind.mixes.get(b.getValue()).id)));
        this.kind.mixes.forEach((mix) -> this.mix.addLabel(ConstraintLabels.copy("mix." + mix.id)));
        this.mix.tooltip(ConstraintLabels.copyTip("mix." + kind.id));

        this.axes = this.axes("axes", List.of((copy) -> copy.x, (copy) -> copy.y, (copy) -> copy.z));
        this.inverted = this.axes("invert." + kind.id, List.of((copy) -> copy.invertX, (copy) -> copy.invertY, (copy) -> copy.invertZ));

        this.even = new UIToggle(ConstraintLabels.copy("even"), false, (b) -> this.edit((copy) ->
        {
            if (copy instanceof CopyScaleModifier scale)
            {
                scale.even.set(b.getValue());
            }
        }));
        this.even.tooltip(ConstraintLabels.copyTip("even"));

        this.offsetX = this.number("offset_x", (copy) -> copy.offsetX);
        this.offsetY = this.number("offset_y", (copy) -> copy.offsetY);
        this.offsetZ = this.number("offset_z", (copy) -> copy.offsetZ);
        ModifierAxisFields.tint(this.offsetX, this.offsetY, this.offsetZ);

        this.along = this.keyedFloat(CopyLocationModifier.class, ConstraintModifier.ALONG, (copy, v) -> copy.along.set(v));
        this.along.limit(0D, 1D);
        this.along.tooltip(ConstraintLabels.common("tip.along"));
        this.alongRow = UI.labelRow(ConstraintLabels.common("along"), this.along);
        this.alongRow.setVisible(kind == CopyKind.LOCATION);
        this.keep = new UIButton(ConstraintLabels.copy("keep"), (b) -> this.keepPlace());
        this.keep.tooltip(ConstraintLabels.copyTip("keep"));

        this.mountConstraint();
    }

    @Override
    protected void addTypeControls()
    {
        UIElement rows = UI.column(
            UI.labelRow(ConstraintLabels.copy("mix"), this.mix),
            UI.labelRow(ConstraintLabels.copy("axes"), AXES_WIDTH, this.axes),
            UI.labelRow(ConstraintLabels.copy("invert"), AXES_WIDTH, this.inverted)
        );

        if (this.kind == CopyKind.SCALE)
        {
            rows.add(this.even);
        }

        this.addTypeControl(UIModifierSections.section(
            "copy.target", ConstraintLabels.common("target"), true,
            this.target,
            this.alongRow,
            UI.labelRow(ConstraintLabels.copy("target_space"), this.targetSpace)
        ));
        this.addTypeControl(UIModifierSections.section(
            "copy.mix", ConstraintLabels.copy("how"), true,
            UI.labelRow(ConstraintLabels.copy("own_space"), this.ownSpace),
            rows
        ));
        this.addTypeControl(UIModifierSections.section(
            "copy.offset", ConstraintLabels.copy("offset"), true,
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.offsetX, this.offsetY, this.offsetZ),
            this.keep
        ));
    }

    private void edit(Consumer<CopyModifier> change)
    {
        if (this.copy != null)
        {
            change.accept(this.copy);
        }
    }

    private UICirculate space(String id, Function<CopyModifier, ValueBoolean> local)
    {
        UICirculate space = new UICirculate((b) ->
        {
            this.edit((copy) -> local.apply(copy).set(b.getValue() == 1));
            this.showBone();
        });

        space.addLabel(ConstraintLabels.copy("space.world"));
        space.addLabel(ConstraintLabels.copy("space.local"));
        space.tooltip(ConstraintLabels.copyTip(id));

        return space;
    }

    private UIElement axes(String tip, List<Function<CopyModifier, ValueBoolean>> values)
    {
        UIToggle[] toggles = new UIToggle[values.size()];

        for (int i = 0; i < toggles.length; i++)
        {
            Function<CopyModifier, ValueBoolean> value = values.get(i);

            toggles[i] = new UIToggle(IKey.constant(AXES.get(i)), false, (b) -> this.edit((copy) -> value.apply(copy).set(b.getValue())));
            toggles[i].tooltip(ConstraintLabels.copyTip(tip));
            this.flags.add(new Flag(toggles[i], value));
        }

        return UI.row(2, 0, UIConstants.CONTROL_HEIGHT, toggles);
    }

    private UITrackpad number(String param, Function<CopyModifier, ValueFloat> value)
    {
        UITrackpad trackpad = this.keyedFloat(CopyModifier.class, param, (copy, v) -> value.apply(copy).set(v));

        trackpad.tooltip(ConstraintLabels.copyTip("offset." + this.kind.id));

        return trackpad;
    }

    /** With this offset nothing moves when the constraint is added. */
    private void keepPlace()
    {
        Vector3f offset = this.copy == null ? null : KeptOffset.find(this, this.copy, this.form);

        if (offset == null)
        {
            this.getContext().notifyError(ConstraintLabels.copy("keep.nothing"));

            return;
        }

        this.oneStep(() ->
        {
            this.write("offset_x", offset.x, this.copy.offsetX);
            this.write("offset_y", offset.y, this.copy.offsetY);
            this.write("offset_z", offset.z, this.copy.offsetZ);
        });
        this.fillTypeFields();
    }

    /** Only a place is somewhere along a bone: its turn and its size are the same in all of it. */
    private void showBone()
    {
        if (this.kind == CopyKind.LOCATION && this.copy != null)
        {
            this.showAlong(this.alongRow, this.target, !this.copy.targetLocal.get());
        }
    }

    @Override
    protected void onTargetChosen()
    {
        this.showBone();
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.copy = modifier instanceof CopyModifier value ? value : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        super.fillTypeFields();

        if (this.copy == null)
        {
            return;
        }

        if (this.copy instanceof CopyLocationModifier location)
        {
            this.along.setValue(this.read(ConstraintModifier.ALONG, location.along));
        }

        this.showBone();
        this.targetSpace.setValue(this.copy.targetLocal.get() ? 1 : 0);
        this.ownSpace.setValue(this.copy.ownLocal.get() ? 1 : 0);
        this.mix.setValue(this.kind.mixes.indexOf(this.copy.getMix()));
        this.flags.forEach((flag) -> flag.toggle().setValue(flag.value().apply(this.copy).get()));
        this.even.setValue(this.copy instanceof CopyScaleModifier scale && scale.even.get());
        this.offsetX.setValue(this.read("offset_x", this.copy.offsetX));
        this.offsetY.setValue(this.read("offset_y", this.copy.offsetY));
        this.offsetZ.setValue(this.read("offset_z", this.copy.offsetZ));
    }
}
