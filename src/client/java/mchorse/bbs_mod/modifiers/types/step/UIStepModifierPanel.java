package mchorse.bbs_mod.modifiers.types.step;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.step.StepClock;
import mchorse.bbs_mod.modifiers.step.StepGroups;
import mchorse.bbs_mod.modifiers.step.StepModifier;
import mchorse.bbs_mod.modifiers.step.StepModifierType;
import mchorse.bbs_mod.modifiers.step.StepVariables;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.Direction;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Inspector for {@link StepModifier}: the step and the offset of the grid, and the targets. The groups of targets are toggles
 * (all on by default; a button turns them all off), the single channels are the bindings of the shared panel, and in the Limb
 * scope the bone tree narrows the Pose group. In a film or an animation state the values are keyed through the animatable
 * sink; in the form editor they are stored on the modifier.
 */
public class UIStepModifierPanel extends UIModifierPanel
{
    public static final IKey STEP = L10n.lang(StepVariables.PREFIX + "step");
    public static final IKey OFFSET = L10n.lang(StepVariables.PREFIX + "offset");
    public static final IKey TARGETS = L10n.lang("bbs.ui.forms.editors.modifiers.step.targets");
    public static final IKey NONE = L10n.lang("bbs.ui.forms.editors.modifiers.step.none");
    public static final IKey PREVIEW_NOTE = L10n.lang("bbs.ui.forms.editors.modifiers.step.preview_note");

    /* Presets of the step, in ticks: on twos, threes and fours */
    private static final int[] PRESETS = {2, 3, 4};

    public final UITrackpad step;
    public final UITrackpad offset;
    public final UIButton none;
    /** The preview of the form editor has no movement: says that the Movement group acts when a player wears the form. */
    private final UILabel previewNote = UI.label(PREVIEW_NOTE);

    private final Map<String, UIToggle> groups = new LinkedHashMap<>();
    private final Map<String, Function<StepModifier, ValueBoolean>> accessors = new LinkedHashMap<>();
    private StepModifier stepModifier;
    private boolean clipLayout;

    public UIStepModifierPanel()
    {
        this.step = this.floatTrackpad("step", (m, v) -> m.step.set(v));
        this.step.limit(StepClock.MIN_STEP, StepClock.MAX_STEP);
        this.step.tooltip(L10n.lang(StepVariables.PREFIX + "step.description"), Direction.BOTTOM);

        this.offset = this.floatTrackpad("offset", (m, v) -> m.offset.set(v));
        this.offset.limit(-StepClock.MAX_OFFSET, StepClock.MAX_OFFSET);
        this.offset.tooltip(L10n.lang(StepVariables.PREFIX + "offset.description"), Direction.BOTTOM);

        this.group(StepGroups.MOVEMENT, (m) -> m.groupMovement);
        this.group(StepGroups.POSE, (m) -> m.groupPose);
        this.group(StepGroups.PROPERTIES, (m) -> m.groupProperties);
        this.group(StepGroups.CLIP, (m) -> m.groupClip);

        this.none = new UIButton(NONE, (b) -> this.turnGroupsOff());

        this.mountLayout();
    }

    private UITrackpad floatTrackpad(String param, BiConsumer<StepModifier, Float> write)
    {
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            if (this.stepModifier == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeFloat(param, v.floatValue());
            }
            else
            {
                write.accept(this.stepModifier, v.floatValue());
            }
        });

        this.wireAnimatableTrackpad(trackpad);

        return trackpad;
    }

    private void group(String id, Function<StepModifier, ValueBoolean> accessor)
    {
        UIToggle toggle = new UIToggle(L10n.lang(StepVariables.PREFIX + id), true, (b) -> this.writeGroup(id, b.getValue()));

        toggle.tooltip(L10n.lang(StepVariables.PREFIX + id + ".description"), Direction.BOTTOM);
        this.groups.put(id, toggle);
        this.accessors.put(id, accessor);
    }

    private void writeGroup(String id, boolean value)
    {
        if (this.stepModifier == null)
        {
            return;
        }

        if (this.animatableSink != null)
        {
            this.animatableSink.writeBoolean(id, value);
        }
        else
        {
            this.accessors.get(id).apply(this.stepModifier).set(value);
        }
    }

    /** One undo step for the groups: the button is a shortcut for "only the bindings and the bones". */
    private void turnGroupsOff()
    {
        if (this.stepModifier == null)
        {
            return;
        }

        if (this.animatableSink != null)
        {
            this.animatableSink.beginEdit();
        }

        try
        {
            for (Map.Entry<String, UIToggle> entry : this.groups.entrySet())
            {
                this.writeGroup(entry.getKey(), false);
                entry.getValue().setValue(false);
            }
        }
        finally
        {
            if (this.animatableSink != null)
            {
                this.animatableSink.endEdit();
            }
        }
    }

    @Override
    protected void addTypeControls()
    {
        UIElement[] buttons = new UIElement[PRESETS.length];

        for (int i = 0; i < PRESETS.length; i++)
        {
            int ticks = PRESETS[i];

            buttons[i] = new UIButton(IKey.constant(String.valueOf(ticks)), (b) -> this.step.setValueAndNotify(ticks));
        }

        this.addTypeControl(UIModifierSections.section(
            "step.timing", UIKeys.C_MODIFIER_TYPE.get(StepModifierType.ID), true,
            UI.labelRow(STEP, this.step),
            UI.row(buttons),
            UI.labelRow(OFFSET, this.offset)
        ));

        UIElement[] rows = new UIElement[this.groups.size() + 2];
        int i = 0;

        for (UIToggle toggle : this.groups.values())
        {
            rows[i++] = toggle;
        }

        rows[i++] = this.none;
        rows[i] = this.previewNote;

        this.addTypeControl(UIModifierSections.section("step.targets", TARGETS, true, rows));
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.stepModifier = modifier instanceof StepModifier ? (StepModifier) modifier : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.stepModifier == null)
        {
            return;
        }

        this.step.setValue(this.read("step", this.stepModifier.step.get()));
        this.offset.setValue(this.read("offset", this.stepModifier.offset.get()));

        for (Map.Entry<String, UIToggle> entry : this.groups.entrySet())
        {
            boolean stored = this.accessors.get(entry.getKey()).apply(this.stepModifier).get();

            entry.getValue().setValue(this.animatableSink != null ? this.animatableSink.readBoolean(entry.getKey(), stored) : stored);
        }

        this.showGroupsForScope();
    }

    /** The clip workspace has the one group of clip tracks; a form or a film has the other three. */
    private void showGroupsForScope()
    {
        boolean clip = this.stepModifier.targetFilter.getScope() == ModifierScope.CLIP;
        boolean note = this.animatableSink == null && !clip;

        if (note != this.previewNote.isVisible())
        {
            this.previewNote.setVisible(note);
            this.clipLayout = !clip;
        }

        for (Map.Entry<String, UIToggle> entry : this.groups.entrySet())
        {
            entry.getValue().setVisible(StepGroups.CLIP.equals(entry.getKey()) == clip);
        }

        if (clip != this.clipLayout)
        {
            this.clipLayout = clip;
            this.relayoutInspector();
        }
    }

    private float read(String param, float stored)
    {
        return this.animatableSink != null ? this.animatableSink.readFloat(param, stored) : stored;
    }
}
