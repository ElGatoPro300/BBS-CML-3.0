package mchorse.bbs_mod.modifiers.types.motion;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.motion.MotionFrame;
import mchorse.bbs_mod.modifiers.motion.MotionModifier;
import mchorse.bbs_mod.modifiers.motion.MotionTolerance;
import mchorse.bbs_mod.modifiers.types.variables.LimbRule;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierAxisFields;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierHeaderAction;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierModeRows;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierChoiceStrip;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

import java.util.List;
import java.util.function.Function;

/**
 * What the inspectors of the modifiers that follow the motion share: which motion counts, from how much on, the direction by hand, and whether each bone goes
 * by itself. What a stored option leaves without use is left out.
 */
public abstract class UIMotionModifierPanel extends UIModifierPanel
{
    private final UITrackpad window;
    private final UIModifierChoiceStrip frame;
    private final UITrackpad cutDistance;
    private final UIModifierChoiceStrip toleranceBy;
    private final UITrackpad minSpeed;
    private final UITrackpad speedFade;
    private final UITrackpad minTurn;
    private final UITrackpad turnFade;
    private final UIToggle manual;
    private final UITrackpad manualX;
    private final UITrackpad manualY;
    private final UITrackpad manualZ;
    private final UIToggle manualWorld;
    private final UIToggle separateBones;

    private final ModifierModeRows modeRows = new ModifierModeRows();
    private UISection motionSection;
    private UISection toleranceSection;
    private UISection directionSection;
    private UIElement[] speedRows;
    private UIElement[] turnRows;
    private UIElement[] toleranceRows;
    private UIElement[] manualRows;
    private MotionModifier motion;

    protected UIMotionModifierPanel()
    {
        this.window = this.number("window", (motion) -> motion.window, "window").limit(0D, MotionModifier.MAX_WINDOW);
        this.minSpeed = this.number("min_speed", (motion) -> motion.minSpeed, "min_speed").limit(0D);
        this.speedFade = this.number("speed_fade", (motion) -> motion.speedFade, "speed_fade").limit(0D);
        this.minTurn = this.number("min_turn", (motion) -> motion.minTurn, "min_turn").limit(0D, 360D);
        this.turnFade = this.number("turn_fade", (motion) -> motion.turnFade, "turn_fade").limit(0D, 360D);
        this.manualX = this.number("manual_x", (motion) -> motion.manualX, "manual_vector");
        this.manualY = this.number("manual_y", (motion) -> motion.manualY, "manual_vector");
        this.manualZ = this.number("manual_z", (motion) -> motion.manualZ, "manual_vector");
        ModifierAxisFields.tint(this.manualX, this.manualY, this.manualZ);

        this.cutDistance = new UITrackpad((v) ->
        {
            if (this.motion != null)
            {
                this.motion.cutDistance.set(v.floatValue());
            }
        });
        this.cutDistance.limit(0D);
        this.cutDistance.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_BREAK_DISTANCE_TOOLTIP, Direction.BOTTOM);

        this.frame = new UIModifierChoiceStrip((b) ->
        {
            if (this.motion != null)
            {
                this.motion.motion.set(MotionFrame.values()[b.getValue()].id);
            }
        });
        this.frame.option(Icons.GLOBE, UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_ANCHOR_WORLD);
        this.frame.option(Icons.MOVE_TO, UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_ANCHOR_FOLLOW_POSITION);
        this.frame.option(Icons.REFRESH, UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_ANCHOR_FOLLOW_ROTATION);
        this.frame.option(Icons.LIMB, MotionLabels.own("frame_own"));
        this.frame.tooltip(MotionLabels.tip("frame"));

        this.toleranceBy = this.toleranceStrip((motion) -> motion.toleranceBy, this::syncRows);

        this.manual = this.stored("manual", (motion) -> motion.manual, () ->
        {
            this.syncRows();
            this.syncTypeRows();
            this.remountTypeControls();
        });
        this.manualWorld = this.stored("manual_world", (motion) -> motion.manualWorld, () -> {});
        this.separateBones = this.stored("separate_bones", (motion) -> motion.separateBones, () -> {});
    }

    /** What a tolerance looks at. */
    protected final UIModifierChoiceStrip toleranceStrip(Function<MotionModifier, ValueString> value, Runnable after)
    {
        UIModifierChoiceStrip strip = new UIModifierChoiceStrip((b) ->
        {
            if (this.motion != null)
            {
                value.apply(this.motion).set(MotionTolerance.By.values()[b.getValue()].id);
                after.run();
            }
        });

        strip.option(Icons.HORIZONTAL_ARROW, UIKeys.FORMS_EDITORS_MODIFIERS_SPEED);
        strip.option(Icons.REFRESH, L10n.lang("bbs.ui.keyframes.track_group.rotation"));
        strip.option(Icons.ALL_DIRECTIONS, MotionLabels.own("by_either"));
        strip.tooltip(MotionLabels.tip("tolerance_by"));

        return strip;
    }

    private UITrackpad number(String param, Function<MotionModifier, ValueFloat> value, String tip)
    {
        UITrackpad trackpad = this.keyedFloat(MotionModifier.class, param, (motion, v) -> value.apply(motion).set(v));

        trackpad.tooltip(MotionLabels.tip(tip), Direction.BOTTOM);

        return trackpad;
    }

    /** A switch that is stored and not keyed. */
    private UIToggle stored(String id, Function<MotionModifier, ValueBoolean> value, Runnable after)
    {
        UIToggle toggle = new UIToggle(MotionLabels.own(id), false, (b) ->
        {
            if (this.motion != null)
            {
                value.apply(this.motion).set(b.getValue());
                after.run();
            }
        });

        toggle.tooltip(MotionLabels.tip(id));

        return toggle;
    }

    /** Adds the shared sections; a panel adds its own before. */
    @Override
    protected void addTypeControls()
    {
        String id = this.sectionPrefix();

        this.speedRows = new UIElement[] {
            UI.labelRow(MotionLabels.own("min_speed"), this.minSpeed), UI.labelRow(MotionLabels.own("speed_fade"), this.speedFade)
        };
        this.turnRows = new UIElement[] {
            UI.labelRow(MotionLabels.own("min_turn"), this.minTurn), UI.labelRow(MotionLabels.own("turn_fade"), this.turnFade)
        };
        this.toleranceRows = new UIElement[] {
            UI.labelRow(MotionLabels.own("tolerance_by"), this.toleranceBy), this.speedRows[0], this.speedRows[1], this.turnRows[0], this.turnRows[1]
        };
        this.manualRows = new UIElement[] {
            this.manual, UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.manualX, this.manualY, this.manualZ), this.manualWorld
        };

        this.motionSection = UIModifierSections.section(
            id + ".motion", UIKeys.FORMS_EDITORS_MODIFIERS_SHAKE_SECTION_MOTION, true,
            UI.labelRow(MotionLabels.own("frame"), this.frame),
            UI.labelRow(MotionLabels.own("window"), this.window),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_BREAK_DISTANCE, this.cutDistance)
        );
        this.toleranceSection = UIModifierSections.section(id + ".tolerance", MotionLabels.own("tolerance"), true, this.toleranceRows);
        this.directionSection = UIModifierSections.section(id + ".direction", MotionLabels.direction(), false, this.manualRows);

        this.addTypeControl(this.motionSection);
        this.addTypeControl(this.toleranceSection);
        this.addTypeControl(this.directionSection);
    }

    /** @return what the ids of the sections of this panel start with, so each type remembers which ones are open */
    protected abstract String sectionPrefix();

    /** @return what a limb can have of its own in this type */
    protected abstract MotionLimbValues limbValues();

    /** Without a stack to change there is no other modifier to make. It is lit while some limb has a value of its own made there. */
    @Override
    protected List<ModifierHeaderAction> createHeaderActions()
    {
        return this.stackEditor == null ? List.of() : List.of(new ModifierHeaderAction(
            Icons.LIMB, this.limbValues().label(), this::openLimbs, () -> this.motion != null && !LimbRule.of(this.motion, this.ruleModifiers()).isEmpty()
        ));
    }

    private void openLimbs(UIContext context)
    {
        if (this.motion != null)
        {
            MotionLimbsMenu.open(context, this.limbValues(), this.form, this.motion, this.ruleModifiers(), this.hostKeys(), this.stackEditor);
        }
    }

    protected final ModifierKeyframeMaps hostKeys()
    {
        return this.animatableSink == null ? null : this.animatableSink.getMaps();
    }

    /** With a direction by hand nothing looks at the motion. */
    @Override
    protected boolean showsTypeControl(UIElement element)
    {
        return this.motion == null || !this.motion.manual.get() || element != this.motionSection && element != this.toleranceSection;
    }

    private void syncRows()
    {
        MotionTolerance.By by = MotionTolerance.By.fromId(this.motion.toleranceBy.get());
        boolean manual = this.motion.manual.get();

        List<UIElement> speed = List.of(this.speedRows);
        List<UIElement> turn = List.of(this.turnRows);
        boolean changed = this.modeRows.layout(this.toleranceSection, this.toleranceRows, (row) -> (by.usesSpeed() || !speed.contains(row)) && (by.usesTurn() || !turn.contains(row)));

        changed |= this.modeRows.layout(this.directionSection, this.manualRows, (row) -> manual || row == this.manual);

        if (changed)
        {
            this.relayoutInspectorKeepingScroll();
        }
    }

    /** Shows the rows of the type that its options use, when a shared one changes. */
    protected void syncTypeRows()
    {}

    @Override
    public void fill(Modifier modifier)
    {
        this.motion = modifier instanceof MotionModifier ? (MotionModifier) modifier : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.motion == null)
        {
            return;
        }

        this.window.setValue(this.read("window", this.motion.window));
        this.frame.setValue(MotionFrame.fromId(this.motion.motion.get()).ordinal());
        this.cutDistance.setValue(this.motion.cutDistance.get());
        this.toleranceBy.setValue(MotionTolerance.By.fromId(this.motion.toleranceBy.get()).ordinal());
        this.minSpeed.setValue(this.read("min_speed", this.motion.minSpeed));
        this.speedFade.setValue(this.read("speed_fade", this.motion.speedFade));
        this.minTurn.setValue(this.read("min_turn", this.motion.minTurn));
        this.turnFade.setValue(this.read("turn_fade", this.motion.turnFade));
        this.manual.setValue(this.motion.manual.get());
        this.manualX.setValue(this.read("manual_x", this.motion.manualX));
        this.manualY.setValue(this.read("manual_y", this.motion.manualY));
        this.manualZ.setValue(this.read("manual_z", this.motion.manualZ));
        this.manualWorld.setValue(this.motion.manualWorld.get());
        this.separateBones.setValue(this.motion.separateBones.get());
        this.syncRows();
    }

    protected final float read(String param, ValueFloat stored)
    {
        return this.animatableSink != null ? this.animatableSink.readFloat(param, stored.get()) : stored.get();
    }

    protected final void write(String param, ValueFloat stored, float value)
    {
        if (this.animatableSink != null)
        {
            this.animatableSink.writeFloat(param, value);
        }
        else
        {
            stored.set(value);
        }
    }

    /** It only means something for the limbs that are chosen, so it goes with their tree. */
    @Override
    protected void onLimbTreeMounted()
    {
        this.separateBones.removeFromParent();

        /* The sections are not there when the inspector only shows what every type has */
        if (this.limbSection.getParent() == this && this.directionSection.getParent() == this)
        {
            this.addAfter(this.limbSection, this.separateBones);
        }
    }

    @Override
    protected void onLimbTreeRemoved()
    {
        this.separateBones.removeFromParent();
    }
}
