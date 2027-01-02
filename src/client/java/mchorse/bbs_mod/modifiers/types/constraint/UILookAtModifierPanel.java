package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.modifiers.constraint.ConstraintAxis;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.constraint.LookAtModifier;
import mchorse.bbs_mod.modifiers.constraint.LookAtWay;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierAxisFields;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;

import java.util.List;
import java.util.function.Function;

/** The inspector of Look At: what it looks at, with which side, and how it turns to it. */
public class UILookAtModifierPanel extends UIConstraintPanel<UIMemberTarget>
{
    private final UICirculate way;
    private final UIToggle rest;
    private final UICirculate forward;
    private final UICirculate up;
    private final UICirculate axis;
    private final UITrackpad limit;
    private final UITrackpad offsetX;
    private final UITrackpad offsetY;
    private final UITrackpad offsetZ;
    private final UITrackpad along;
    private final UIElement alongRow;
    private final UITrackpad travel;
    private final UITrackpad minX;
    private final UITrackpad maxX;
    private final UITrackpad minY;
    private final UITrackpad maxY;
    /** The rows that the way it turns has. */
    private final UIElement rows = UI.column();

    private LookAtModifier look;
    private LookAtWay shown;
    private boolean shownRest;
    private boolean shownSwitch;

    public UILookAtModifierPanel()
    {
        super(UIMemberTarget::new);

        this.way = new UICirculate((b) ->
        {
            if (this.look != null)
            {
                this.look.way.set(LookAtWay.values()[b.getValue()].id);
                this.fillWay();
            }
        });

        for (LookAtWay way : LookAtWay.values())
        {
            this.way.addLabel(ConstraintLabels.look("way." + way.id));
        }

        this.way.tooltip(ConstraintLabels.lookTip("way"));
        this.rest = new UIToggle(ConstraintLabels.look("rest"), (b) ->
        {
            if (this.look != null)
            {
                this.look.rest.set(b.getValue());
                this.fillWay();
            }
        });
        this.rest.tooltip(ConstraintLabels.lookTip("rest"));
        this.forward = ConstraintAxes.create(ConstraintLabels.lookTip("forward"), (axis) -> this.chooseAxis((look) -> look.forward, axis));
        this.up = ConstraintAxes.create(ConstraintLabels.lookTip("up"), (axis) -> this.chooseAxis((look) -> look.up, axis));
        this.axis = ConstraintAxes.createLines(ConstraintLabels.lookTip("axis"), (axis) -> this.chooseAxis((look) -> look.axis, axis));

        this.limit = this.number("limit", "limit", (look) -> look.limit);
        this.limit.limit(0D, 180D);
        this.offsetX = this.number("offset_x", "offset", (look) -> look.offsetX);
        this.offsetY = this.number("offset_y", "offset", (look) -> look.offsetY);
        this.offsetZ = this.number("offset_z", "offset", (look) -> look.offsetZ);
        ModifierAxisFields.tint(this.offsetX, this.offsetY, this.offsetZ);
        this.along = this.number(ConstraintModifier.ALONG, "travel", (look) -> look.along);
        this.along.limit(0D, 1D);
        this.along.tooltip(ConstraintLabels.common("tip.along"));
        this.alongRow = UI.labelRow(ConstraintLabels.common("along"), this.along);
        this.travel = this.number("travel", "travel", (look) -> look.travel);
        this.travel.limit(0D, 64D);
        this.minX = this.number("min_x", "sides", (look) -> look.minX);
        this.maxX = this.number("max_x", "sides", (look) -> look.maxX);
        this.minY = this.number("min_y", "heights", (look) -> look.minY);
        this.maxY = this.number("max_y", "heights", (look) -> look.maxY);

        for (UITrackpad trackpad : List.of(this.minX, this.maxX, this.minY, this.maxY))
        {
            trackpad.limit(-64D, 64D);
        }

        this.mountConstraint();
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section("look_at.target", ConstraintLabels.common("target"), true, this.target, this.alongRow));
        this.addTypeControl(UIModifierSections.section(
            "look_at.way", ConstraintLabels.look("way"), true,
            this.way,
            this.rows
        ));
        this.addTypeControl(UIModifierSections.section(
            "look_at.offset", ConstraintLabels.look("offset"), true,
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.offsetX, this.offsetY, this.offsetZ)
        ));
    }

    private UITrackpad number(String param, String tip, Function<LookAtModifier, ValueFloat> value)
    {
        UITrackpad trackpad = this.keyedFloat(LookAtModifier.class, param, (look, v) -> value.apply(look).set(v));

        trackpad.tooltip(ConstraintLabels.lookTip(tip));

        return trackpad;
    }

    private void chooseAxis(Function<LookAtModifier, ValueFloat> value, int axis)
    {
        if (this.look != null)
        {
            value.apply(this.look).set((float) axis);
            this.syncAxes();
        }
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.look = modifier instanceof LookAtModifier value ? value : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        super.fillTypeFields();

        if (this.look == null)
        {
            return;
        }

        this.limit.setValue(this.read("limit", this.look.limit));
        this.offsetX.setValue(this.read("offset_x", this.look.offsetX));
        this.offsetY.setValue(this.read("offset_y", this.look.offsetY));
        this.offsetZ.setValue(this.read("offset_z", this.look.offsetZ));
        this.along.setValue(this.read(ConstraintModifier.ALONG, this.look.along));
        this.showAlong(this.alongRow, this.target, true);
        this.travel.setValue(this.read("travel", this.look.travel));
        this.minX.setValue(this.read("min_x", this.look.minX));
        this.maxX.setValue(this.read("max_x", this.look.maxX));
        this.minY.setValue(this.read("min_y", this.look.minY));
        this.maxY.setValue(this.read("max_y", this.look.maxY));
        this.fillWay();
        this.syncAxes();
    }

    @Override
    protected void onLimbTreeMounted()
    {
        this.refillWay();
    }

    @Override
    protected void onLimbTreeRemoved()
    {
        this.refillWay();
    }

    @Override
    protected void onTargetChosen()
    {
        this.refillWay();
    }

    private void refillWay()
    {
        if (this.look != null)
        {
            this.showAlong(this.alongRow, this.target, true);
            this.fillWay();
        }
    }

    /** Each way has its own numbers, and only those are there. What is ahead at rest is only of a bone that looks at another one of its form. */
    private void fillWay()
    {
        LookAtWay way = this.look.getWay();

        boolean resting = this.target.isOwnBone() && this.look.targetFilter.getScope() == ModifierScope.LIMB;
        boolean rest = resting && this.look.rest.get();

        this.way.setValue(way.ordinal());
        this.rest.setValue(rest);

        if (way == this.shown && rest == this.shownRest && resting == this.shownSwitch)
        {
            return;
        }

        this.shown = way;
        this.shownRest = rest;
        this.shownSwitch = resting;
        this.rows.removeAll();

        if (resting)
        {
            this.rows.add(this.rest);
        }

        /* What slides goes across a side, whatever is ahead at rest */
        if (!rest || way == LookAtWay.SLIDE)
        {
            this.rows.add(UI.labelRow(ConstraintLabels.look("forward"), this.forward));
        }

        if (way == LookAtWay.UP || way == LookAtWay.SLIDE)
        {
            this.rows.add(UI.labelRow(ConstraintLabels.look("up"), this.up));
        }
        else if (way == LookAtWay.AXIS)
        {
            this.rows.add(UI.labelRow(ConstraintLabels.look("axis"), this.axis));
        }

        if (way == LookAtWay.SLIDE)
        {
            this.rows.add(
                UI.labelRow(ConstraintLabels.look("travel"), this.travel),
                UI.labelRow(ConstraintLabels.look("sides"), UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.minX, this.maxX)),
                UI.labelRow(ConstraintLabels.look("heights"), UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.minY, this.maxY))
            );
        }
        else
        {
            this.rows.add(UI.labelRow(ConstraintLabels.look("limit"), this.limit));
        }

        this.relayoutInspector();
    }

    /** Neither the top nor what it turns around can be on the line of the side that looks. */
    private void syncAxes()
    {
        ConstraintAxes.keepApart(this.look.forward, this.look.up);
        ConstraintAxes.keepApart(this.look.forward, this.look.axis);
        this.forward.setValue(ConstraintAxis.at(this.look.forward.get()).ordinal());
        this.up.setValue(ConstraintAxis.at(this.look.up.get()).ordinal());
        this.axis.setValue(ConstraintAxis.at(this.look.axis.get()).ordinal() % 3);
    }
}
