package mchorse.bbs_mod.modifiers.types.spring;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.motion.MotionFrame;
import mchorse.bbs_mod.modifiers.spring.SpringCurve;
import mchorse.bbs_mod.modifiers.spring.SpringModifier;
import mchorse.bbs_mod.modifiers.types.motion.MotionLabels;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierModeRows;
import mchorse.bbs_mod.modifiers.ui.panel.UIAxisRow;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierChoiceStrip;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

import java.util.function.Function;

/** Inspector for {@link SpringModifier}: the spring, how much of the motion goes after it, which motion counts, and how the limbs hang. */
public class UISpringModifierPanel extends UIModifierPanel
{
    private final UITrackpad speed;
    private final UITrackpad bounce;
    private final UITrackpad positionX;
    private final UITrackpad positionY;
    private final UITrackpad positionZ;
    private final UITrackpad turn;
    private final UITrackpad size;
    private final UITrackpad maxDistance;
    private final UITrackpad chainDelay;
    private final UIModifierChoiceStrip frame;
    private final UITrackpad cutDistance;
    private final UIToggle keepJoints;
    private final UIToggle separateBones;

    private final ModifierModeRows modeRows = new ModifierModeRows();
    private UISection limbsSection;
    private UIElement[] limbRows;
    private SpringModifier spring;

    public UISpringModifierPanel()
    {
        this.speed = this.number("speed", (spring) -> spring.speed, "speed").limit(SpringCurve.MIN_SPEED, SpringCurve.MAX_SPEED);
        this.bounce = this.number("bounce", (spring) -> spring.bounce, "bounce").limit(0D, SpringCurve.MAX_BOUNCE);
        this.positionX = this.number("position_x", (spring) -> spring.positionX, "position");
        this.positionY = this.number("position_y", (spring) -> spring.positionY, "position");
        this.positionZ = this.number("position_z", (spring) -> spring.positionZ, "position");
        this.turn = this.number("turn", (spring) -> spring.turn, "turn");
        this.size = this.number("size", (spring) -> spring.size, "size");
        this.maxDistance = this.number("max_distance", (spring) -> spring.maxDistance, "max_distance").limit(0D);
        this.chainDelay = this.number("chain_delay", (spring) -> spring.chainDelay, "chain_delay").limit(0D, 2D);

        this.cutDistance = new UITrackpad((v) ->
        {
            if (this.spring != null)
            {
                this.spring.cutDistance.set(v.floatValue());
            }
        });
        this.cutDistance.limit(0D);
        this.cutDistance.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_BREAK_DISTANCE_TOOLTIP, Direction.BOTTOM);

        this.frame = new UIModifierChoiceStrip((b) ->
        {
            if (this.spring != null)
            {
                this.spring.motion.set(MotionFrame.values()[b.getValue()].id);
            }
        });
        this.frame.option(Icons.GLOBE, UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_ANCHOR_WORLD);
        this.frame.option(Icons.MOVE_TO, UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_ANCHOR_FOLLOW_POSITION);
        this.frame.option(Icons.REFRESH, UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_ANCHOR_FOLLOW_ROTATION);
        this.frame.option(Icons.LIMB, MotionLabels.own("frame_own"));
        this.frame.tooltip(MotionLabels.tip("frame"));

        this.keepJoints = this.stored("keep_joints", (spring) -> spring.keepJoints, () -> {});
        this.separateBones = this.stored("separate_bones", (spring) -> spring.separateBones, this::syncRows);

        this.mountLayout();
    }

    private UITrackpad number(String param, Function<SpringModifier, ValueFloat> value, String tip)
    {
        UITrackpad trackpad = this.keyedFloat(SpringModifier.class, param, (spring, v) -> value.apply(spring).set(v));

        trackpad.tooltip(SpringLabels.tip(tip), Direction.BOTTOM);

        return trackpad;
    }

    /** A switch that is stored and not keyed. */
    private UIToggle stored(String id, Function<SpringModifier, ValueBoolean> value, Runnable after)
    {
        UIToggle toggle = new UIToggle(SpringLabels.own(id), false, (b) ->
        {
            if (this.spring != null)
            {
                value.apply(this.spring).set(b.getValue());
                after.run();
            }
        });

        toggle.tooltip(SpringLabels.tip(id));

        return toggle;
    }

    @Override
    protected void addTypeControls()
    {
        this.limbRows = new UIElement[] {this.keepJoints, this.separateBones, UI.labelRow(SpringLabels.own("chain_delay"), this.chainDelay)};

        this.addTypeControl(UIModifierSections.section(
            "spring.spring", UIKeys.C_MODIFIER_TYPE.get(SpringModifier.ID), true,
            UI.labelRow(SpringLabels.own("speed"), this.speed),
            UI.labelRow(SpringLabels.own("bounce"), this.bounce),
            UI.labelRow(SpringLabels.own("position"), new UIAxisRow(this.positionX, this.positionY, this.positionZ)),
            UI.labelRow(SpringLabels.own("turn"), this.turn),
            UI.labelRow(SpringLabels.own("size"), this.size),
            UI.labelRow(SpringLabels.own("max_distance"), this.maxDistance)
        ));

        this.limbsSection = UIModifierSections.section("spring.limbs", SpringLabels.own("limbs"), true, this.limbRows);

        this.addTypeControl(this.limbsSection);
        this.addTypeControl(UIModifierSections.section(
            "spring.motion", UIKeys.FORMS_EDITORS_MODIFIERS_SHAKE_SECTION_MOTION, false,
            UI.labelRow(MotionLabels.own("frame"), this.frame),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_BREAK_DISTANCE, this.cutDistance)
        ));
    }

    /** The delay along a chain is of the bones that go by themselves. */
    private void syncRows()
    {
        boolean separate = this.spring.separateBones.get();

        if (this.modeRows.layout(this.limbsSection, this.limbRows, (row) -> separate || row != this.limbRows[2]))
        {
            this.relayoutInspectorKeepingScroll();
        }
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.spring = modifier instanceof SpringModifier spring ? spring : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.spring == null)
        {
            return;
        }

        this.show(this.speed, this.spring.speed);
        this.show(this.bounce, this.spring.bounce);
        this.show(this.positionX, this.spring.positionX);
        this.show(this.positionY, this.spring.positionY);
        this.show(this.positionZ, this.spring.positionZ);
        this.show(this.turn, this.spring.turn);
        this.show(this.size, this.spring.size);
        this.show(this.maxDistance, this.spring.maxDistance);
        this.show(this.chainDelay, this.spring.chainDelay);
        this.frame.setValue(MotionFrame.fromId(this.spring.motion.get()).ordinal());
        this.cutDistance.setValue(this.spring.cutDistance.get());
        this.keepJoints.setValue(this.spring.keepJoints.get());
        this.separateBones.setValue(this.spring.separateBones.get());
        this.syncRows();
    }

    private void show(UITrackpad trackpad, ValueFloat stored)
    {
        trackpad.setValue(this.animatableSink != null ? this.animatableSink.readFloat(stored.getId(), stored.get()) : stored.get());
    }
}
