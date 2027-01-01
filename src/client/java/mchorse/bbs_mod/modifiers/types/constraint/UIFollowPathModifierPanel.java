package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.constraint.ConstraintAxis;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.constraint.FollowPathModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierAxisFields;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierChoiceStrip;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.path.ReplayPathActions;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.function.Function;

/** The inspector of Follow Path: which path, how far along it, how it is turned and where from it. */
public class UIFollowPathModifierPanel extends UIModifierPanel
{
    private static final String[] AXES = {"+X", "+Y", "+Z", "-X", "-Y", "-Z"};

    private final UIPathTarget target;
    private final UIModifierChoiceStrip advance;
    private final UITrackpad progress;
    private final UITrackpad distance;
    private final UIElement along = UI.column();
    private final UIButton go;
    private final UIToggle turn;
    private final UICirculate forward;
    private final UICirculate up;
    private final UIToggle pointSize;
    private final UITrackpad offsetX;
    private final UITrackpad offsetY;
    private final UITrackpad offsetZ;

    private FollowPathModifier path;

    public UIFollowPathModifierPanel()
    {
        this.target = new UIPathTarget(this::choose, this::relayoutInspector);
        this.keyedParams(this.target.getReplayPicker(), ConstraintModifier.TARGET_REPLAY);
        this.keyedParams(this.target.getPathButton(), ConstraintModifier.TARGET_MEMBER);

        this.advance = new UIModifierChoiceStrip((b) ->
        {
            if (this.path != null)
            {
                this.path.byDistance.set(b.getValue() == 1);
                this.fillAdvance();
            }
        });
        this.advance.option(Icons.GRAPH, ConstraintLabels.path("progress"));
        this.advance.option(Icons.LINE, ConstraintLabels.path("distance"));
        this.advance.tooltip(ConstraintLabels.pathTip("advance"));

        this.progress = this.number("progress", (path) -> path.progress);
        this.distance = this.number("distance", (path) -> path.distance);
        this.go = new UIButton(UIKeys.ANCHOR_PATH_GO, (b) -> this.goAlong());
        this.go.tooltip(UIKeys.ANCHOR_PATH_GO_TOOLTIP);

        this.turn = this.keyedToggle(FollowPathModifier.class, ConstraintLabels.path("follow"), "follow", (path, v) -> path.follow.set(v));
        this.turn.tooltip(ConstraintLabels.pathTip("follow"));
        this.forward = this.axis((path) -> path.forward, "forward");
        this.up = this.axis((path) -> path.up, "up");
        this.pointSize = this.keyedToggle(FollowPathModifier.class, ConstraintLabels.path("point_size"), "point_size", (path, v) -> path.pointSize.set(v));
        this.pointSize.tooltip(ConstraintLabels.pathTip("point_size"));

        this.offsetX = this.number("offset_x", (path) -> path.offsetX);
        this.offsetY = this.number("offset_y", (path) -> path.offsetY);
        this.offsetZ = this.number("offset_z", (path) -> path.offsetZ);
        ModifierAxisFields.tint(this.offsetX, this.offsetY, this.offsetZ);

        this.mountLayout();
        this.enabled.tooltip(ConstraintLabels.common("tip.enabled"));
        this.envelope.tooltip(ConstraintLabels.common("tip.influence"));
    }

    @Override
    protected IKey envelopeLabel()
    {
        return ConstraintLabels.common("influence");
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section("follow_path.target", UIKeys.FORMS_PATH_TITLE, true, this.target));
        this.addTypeControl(UIModifierSections.section(
            "follow_path.advance", ConstraintLabels.path("advance"), true,
            UI.labelRow(ConstraintLabels.path("advance"), this.advance),
            this.along,
            this.go
        ));
        this.addTypeControl(UIModifierSections.section(
            "follow_path.turn", ConstraintLabels.path("direction"), true,
            this.turn,
            UI.labelRow(ConstraintLabels.path("forward"), this.forward),
            UI.labelRow(ConstraintLabels.path("up"), this.up),
            this.pointSize
        ));
        this.addTypeControl(UIModifierSections.section(
            "follow_path.offset", ConstraintLabels.path("offset"), true,
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.offsetX, this.offsetY, this.offsetZ)
        ));
    }

    private UITrackpad number(String param, Function<FollowPathModifier, ValueFloat> value)
    {
        UITrackpad trackpad = this.keyedFloat(FollowPathModifier.class, param, (path, v) -> value.apply(path).set(v));

        trackpad.tooltip(ConstraintLabels.pathTip(param.startsWith("offset") ? "offset" : param));

        return trackpad;
    }

    private UICirculate axis(Function<FollowPathModifier, ValueFloat> value, String tip)
    {
        UICirculate axis = new UICirculate((b) ->
        {
            if (this.path != null)
            {
                value.apply(this.path).set((float) b.getValue());
                this.syncAxes();
            }
        });

        for (String label : AXES)
        {
            axis.addLabel(IKey.constant(label));
        }

        axis.tooltip(ConstraintLabels.pathTip(tip));

        return axis;
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.path = modifier instanceof FollowPathModifier ? (FollowPathModifier) modifier : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.path == null)
        {
            return;
        }

        this.progress.setValue(this.read("progress", this.path.progress));
        this.distance.setValue(this.read("distance", this.path.distance));
        this.turn.setValue(this.read("follow", this.path.follow.get()));
        this.pointSize.setValue(this.read("point_size", this.path.pointSize.get()));
        this.offsetX.setValue(this.read("offset_x", this.path.offsetX));
        this.offsetY.setValue(this.read("offset_y", this.path.offsetY));
        this.offsetZ.setValue(this.read("offset_z", this.path.offsetZ));
        this.fillTarget();
        this.fillAdvance();
        this.syncAxes();
    }

    private void fillTarget()
    {
        this.target.set(this.path, this.form, this.read(this.path.targetReplay), this.read(this.path.targetMember));
    }

    /** Only the number of the way it advances by is there. */
    private void fillAdvance()
    {
        UITrackpad shown = this.path.byDistance.get() ? this.distance : this.progress;

        this.advance.setValue(this.path.byDistance.get() ? 1 : 0);
        this.go.setEnabled(this.animatableSink != null && this.target.getPath() != null);

        if (shown.getParent() == null)
        {
            this.along.removeAll();
            this.along.add(UI.labelRow(ConstraintLabels.path(this.path.getAdvance()), shown));
            this.relayoutInspector();
        }
    }

    /** The top cannot be on the line of the front: that side is skipped. */
    private void syncAxes()
    {
        ConstraintAxis front = ConstraintAxis.at(this.path.forward.get());

        if (front.isAlong(ConstraintAxis.at(this.path.up.get())))
        {
            this.path.up.set((float) (front == ConstraintAxis.Y || front == ConstraintAxis.NEGATIVE_Y ? ConstraintAxis.Z : ConstraintAxis.Y).ordinal());
        }

        this.forward.setValue(front.ordinal());
        this.up.setValue(ConstraintAxis.at(this.path.up.get()).ordinal());
    }

    /** The replay and its path are one step of undo. */
    private void choose(String uid, String member)
    {
        if (this.path == null)
        {
            return;
        }

        this.oneStep(() ->
        {
            this.write(ConstraintModifier.TARGET_REPLAY, uid, this.path.targetReplay);
            this.write(ConstraintModifier.TARGET_MEMBER, member, this.path.targetMember);
        });
        this.fillTarget();
        this.fillAdvance();
    }

    /** Two keyframes that take it from the start of the path to its end. */
    private void goAlong()
    {
        PathForm form = this.target.getPath();

        if (this.path == null || this.animatableSink == null || form == null)
        {
            return;
        }

        String param = this.path.getAdvance();
        float tick = this.animatableSink.getTick();
        float end = this.path.byDistance.get() ? form.getCurve().getLength() : 1F;

        this.oneStep(() ->
        {
            this.animatableSink.writeFloatAt(param, tick, 0F);
            this.animatableSink.writeFloatAt(param, tick + ReplayPathActions.DURATION, end);
        });
        this.fillTypeFields();
    }

    private float read(String param, ValueFloat stored)
    {
        return this.animatableSink != null ? this.animatableSink.readFloat(param, stored.get()) : stored.get();
    }

    private boolean read(String param, boolean stored)
    {
        return this.animatableSink != null ? this.animatableSink.readBoolean(param, stored) : stored;
    }

    private String read(ValueString stored)
    {
        return this.animatableSink != null
            ? this.path.getText(this.animatableSink.getKeyContext(), this.animatableSink.getMaps(), this.animatableSink.getTick(), stored)
            : stored.get();
    }

    private void write(String param, String text, ValueString stored)
    {
        if (this.animatableSink != null)
        {
            this.animatableSink.writeString(param, text);
        }
        else
        {
            stored.set(text);
        }
    }
}
