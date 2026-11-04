package mchorse.bbs_mod.modifiers.types.array;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.array.ArrayFitType;
import mchorse.bbs_mod.modifiers.array.ArrayModifier;
import mchorse.bbs_mod.modifiers.array.ArrayObjectMode;
import mchorse.bbs_mod.modifiers.array.ArraySpace;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.types.color.ReplayChoice;
import mchorse.bbs_mod.modifiers.ui.limb.UIMemberSelector;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.UIReplayPicker;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.context.UIInterpolationContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.framework.tooltips.InterpolationTooltip;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.interps.Interpolations;

import java.util.function.BiConsumer;

/**
 * Inspector for {@link ArrayModifier}. Animatable parameters (length, offsets, delay, opacity, fade in,
 * reverse) go through the timeline sink when one is mounted; the rest (fit type, count, space, delay of the
 * position, curve, shadows, propagate, copy time) are plain stored values.
 */
public class UIArrayModifierPanel extends UIModifierPanel
{
    public final UICirculate fitType;
    public final UITrackpad count;
    public final UITrackpad length;
    public final UITrackpad relativeX;
    public final UITrackpad relativeY;
    public final UITrackpad relativeZ;
    public final UITrackpad constantX;
    public final UITrackpad constantY;
    public final UITrackpad constantZ;
    public final UICirculate space;
    public final UITrackpad delay;
    public final UIToggle delayPosition;
    public final UITrackpad minOpacity;
    public final UIButton fadeCurve;
    public final UIToggle reverseOpacity;
    public final UITrackpad fadeIn;
    public final UIToggle shadows;
    public final UIToggle propagate;
    public final UIToggle laterUseCopyTime;

    private final UIReplayPicker objectPicker = new UIReplayPicker(this::setObject, this::relayoutInspector);
    private final UICirculate objectMode = new UICirculate((b) ->
    {
        if (this.array != null)
        {
            this.writeIndex("object_mode", b.getValue(), this.array.objectMode);
            this.rebuildOffsetSection();
        }
    });
    private final UIMemberSelector memberSelector = new UIMemberSelector(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT_MEMBER, this::setMember);

    private ArrayModifier array;
    private UISection countSection;
    private UISection offsetSection;

    public UIArrayModifierPanel()
    {
        this.fitType = new UICirculate((b) ->
        {
            if (this.array != null)
            {
                this.writeIndex("fit_type", b.getValue(), this.array.fitType);
                this.rebuildCountSection();
            }
        });
        this.fitType.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_FIT_FIXED);
        this.fitType.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_FIT_LENGTH);
        this.fitType.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_FIT_TYPE_TOOLTIP);

        this.count = this.floatTrackpad("count", (a, v) -> a.count.set(v));
        this.count.limit(1D).integer();
        this.count.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_COUNT_TOOLTIP, Direction.BOTTOM);

        this.length = this.floatTrackpad("length", (a, v) -> a.length.set(v));
        this.length.limit(0D);
        this.length.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_LENGTH_TOOLTIP, Direction.BOTTOM);

        this.relativeX = this.floatTrackpad("relative_x", (a, v) -> a.relativeX.set(v));
        this.relativeY = this.floatTrackpad("relative_y", (a, v) -> a.relativeY.set(v));
        this.relativeZ = this.floatTrackpad("relative_z", (a, v) -> a.relativeZ.set(v));
        this.constantX = this.floatTrackpad("constant_x", (a, v) -> a.constantX.set(v));
        this.constantY = this.floatTrackpad("constant_y", (a, v) -> a.constantY.set(v));
        this.constantZ = this.floatTrackpad("constant_z", (a, v) -> a.constantZ.set(v));

        /* Each axis in its colour, as in the transform rows */
        for (UITrackpad[] axes : new UITrackpad[][] {{this.relativeX, this.relativeY, this.relativeZ}, {this.constantX, this.constantY, this.constantZ}})
        {
            axes[0].textbox.setColor(Colors.RED);
            axes[1].textbox.setColor(Colors.GREEN);
            axes[2].textbox.setColor(Colors.BLUE);
        }

        this.space = new UICirculate((b) ->
        {
            if (this.array != null)
            {
                this.writeIndex("offset_space", b.getValue(), this.array.offsetSpace);
            }
        });
        this.space.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_SPACE_LOCAL);
        this.space.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_SPACE_WORLD);
        this.space.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_SPACE_TOOLTIP);

        this.delay = this.floatTrackpad("delay", (a, v) -> a.delay.set(v));
        this.delay.limit(0D);
        this.delay.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_DELAY_TOOLTIP, Direction.BOTTOM);

        this.delayPosition = this.boolToggle(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_DELAY_POSITION, "delay_position", (a, v) -> a.delayPosition.set(v));
        this.delayPosition.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_DELAY_POSITION_TOOLTIP);

        this.minOpacity = this.floatTrackpad("min_opacity", (a, v) -> a.minOpacity.set(v));
        this.minOpacity.limit(0D, 1D);

        this.fadeCurve = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_INTERPOLATION, (b) -> this.editFade());
        this.fadeCurve.tooltip(new InterpolationTooltip(0F, 0.5F, () -> this.array == null ? Interpolations.LINEAR : this.array.fadeCurve));

        this.reverseOpacity = this.boolToggle(
            UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_REVERSE_OPACITY, "reverse_opacity", (a, v) -> a.reverseOpacity.set(v)
        );
        this.reverseOpacity.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_REVERSE_OPACITY_TOOLTIP);

        this.fadeIn = this.floatTrackpad("fade_in", (a, v) -> a.fadeIn.set(v));
        this.fadeIn.limit(0D);
        this.fadeIn.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_FADE_IN_TOOLTIP, Direction.BOTTOM);

        this.shadows = this.boolToggle(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SHADOWS, "shadows", (a, v) -> a.shadows.set(v));
        this.shadows.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SHADOWS_TOOLTIP);

        this.propagate = this.boolToggle(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_PROPAGATE, "propagate", (a, v) -> a.propagate.set(v));
        this.propagate.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_PROPAGATE_TOOLTIP);

        this.laterUseCopyTime = this.boolToggle(
            UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_LATER_COPY_TIME, "later_use_copy_time", (a, v) -> a.laterUseCopyTime.set(v)
        );
        this.laterUseCopyTime.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_LATER_COPY_TIME_TOOLTIP);

        this.objectPicker.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT_TOOLTIP);
        this.objectMode.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT_MODE_FORM);
        this.objectMode.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT_MODE_MEMBERS);
        this.objectMode.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT_MODE_TOOLTIP);

        this.mountLayout();
    }

    private UITrackpad floatTrackpad(String param, BiConsumer<ArrayModifier, Float> write)
    {
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            if (this.array == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeFloat(param, v.floatValue());
            }
            else
            {
                write.accept(this.array, v.floatValue());
            }
        });

        this.wireAnimatableTrackpad(trackpad, param);

        return trackpad;
    }

    private UIToggle boolToggle(IKey label, String param, BiConsumer<ArrayModifier, Boolean> write)
    {
        return new UIToggle(label, false, (b) ->
        {
            if (this.array == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeBoolean(param, b.getValue());
            }
            else
            {
                write.accept(this.array, b.getValue());
            }
        });
    }

    @Override
    protected void addTypeControls()
    {
        this.countSection = UIModifierSections.section("array.count", UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_SECTION_COUNT, true);

        this.addTypeControl(this.countSection);
        this.offsetSection = UIModifierSections.section("array.offset", UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_SECTION_OFFSET, true);

        this.addTypeControl(this.offsetSection);
        this.addTypeControl(UIModifierSections.section(
            "array.time", UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_SECTION_TIME, true,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_DELAY, this.delay),
            this.delayPosition,
            this.laterUseCopyTime
        ));
        this.addTypeControl(UIModifierSections.section(
            "array.opacity", UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SECTION_OPACITY, true,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_MIN_OPACITY, this.minOpacity),
            this.fadeCurve,
            this.reverseOpacity,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_FADE_IN, this.fadeIn)
        ));
        this.rebuildCountSection();
        this.rebuildOffsetSection();
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.array = modifier instanceof ArrayModifier ? (ArrayModifier) modifier : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.array == null)
        {
            return;
        }

        this.fitType.setValue(ArrayFitType.fromIndex(this.readIndex("fit_type", this.array.fitType)).ordinal());
        this.count.setValue(this.readFloat("count", this.array.count.get()));
        this.length.setValue(this.readFloat("length", this.array.length.get()));
        this.relativeX.setValue(this.readFloat("relative_x", this.array.relativeX.get()));
        this.relativeY.setValue(this.readFloat("relative_y", this.array.relativeY.get()));
        this.relativeZ.setValue(this.readFloat("relative_z", this.array.relativeZ.get()));
        this.constantX.setValue(this.readFloat("constant_x", this.array.constantX.get()));
        this.constantY.setValue(this.readFloat("constant_y", this.array.constantY.get()));
        this.constantZ.setValue(this.readFloat("constant_z", this.array.constantZ.get()));
        this.space.setValue(ArraySpace.fromIndex(this.readIndex("offset_space", this.array.offsetSpace)).ordinal());
        this.delay.setValue(this.readFloat("delay", this.array.delay.get()));
        this.delayPosition.setValue(this.readBoolean("delay_position", this.array.delayPosition.get()));
        this.minOpacity.setValue(this.readFloat("min_opacity", this.array.minOpacity.get()));
        this.reverseOpacity.setValue(this.readBoolean("reverse_opacity", this.array.reverseOpacity.get()));
        this.fadeIn.setValue(this.readFloat("fade_in", this.array.fadeIn.get()));
        this.shadows.setValue(this.readBoolean("shadows", this.array.shadows.get()));
        this.propagate.setValue(this.readBoolean("propagate", this.array.propagate.get()));
        this.laterUseCopyTime.setValue(this.readBoolean("later_use_copy_time", this.array.laterUseCopyTime.get()));
        this.rebuildCountSection();
        this.rebuildOffsetSection();
    }

    private void setObject(String uid)
    {
        if (this.array != null)
        {
            this.writeText("object_replay", uid, this.array.objectReplay);

            /* On a film the limb is keyed on its own; only the stored one is put back with the replay */
            if (this.animatableSink == null)
            {
                this.array.objectMember.set("");
            }

            this.rebuildOffsetSection();
        }
    }

    private void setMember(String path)
    {
        if (this.array != null)
        {
            this.writeText("object_member", path, this.array.objectMember);
            this.rebuildOffsetSection();
        }
    }

    /**
     * The offset object needs a film (only a film has replays), so outside one its row is left out. In a film it
     * says when the replay that was chosen is no longer there.
     */
    private void rebuildOffsetSection()
    {
        Film film = ReplayChoice.filmOf(this.getContext());
        String uid = this.array == null ? "" : this.readText("object_replay", this.array.objectReplay.get());

        this.offsetSection.fields.removeAll();
        this.offsetSection.fields.add(
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_SPACE, this.space),
            UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_RELATIVE),
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.relativeX, this.relativeY, this.relativeZ),
            UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_CONSTANT),
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.constantX, this.constantY, this.constantZ)
        );

        if (film != null)
        {
            UIFilmPanel panel = ReplayChoice.panelOf(this.getContext());

            this.objectPicker.set(film, uid, panel == null ? null : panel.replayEditor.getReplay());

            if (!uid.isEmpty() && ReplayChoice.find(film, uid) == null)
            {
                this.offsetSection.fields.add(new UIText().text(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT_MISSING).color(Colors.ORANGE, true));
            }

            this.objectPicker.marginTop(3);
            this.offsetSection.fields.add(UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT), this.objectPicker);

            if (!uid.isEmpty())
            {
                this.objectMode.setValue(ArrayObjectMode.fromIndex(this.readIndex("object_mode", this.array.objectMode)).ordinal());
                this.offsetSection.fields.add(UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT_MODE, this.objectMode));

                if (ArrayObjectMode.fromIndex(this.readIndex("object_mode", this.array.objectMode)) == ArrayObjectMode.MEMBERS)
                {
                    Replay target = ReplayChoice.find(film, uid);

                    this.memberSelector.set(target == null ? null : target.form.get(), this.readText("object_member", this.array.objectMember.get()));
                    this.offsetSection.fields.add(this.memberSelector);
                }
            }
        }

        this.relayoutInspector();
    }

    private void editFade()
    {
        UIContext context = this.getContext();

        if (this.array != null && context != null)
        {
            context.replaceContextMenu(new UIInterpolationContextMenu(this.array.fadeCurve));
        }
    }

    /**
     * A fixed count shows the count; a fit to length shows the length instead. The rows are put together
     * again (a hidden row would keep its room in the column).
     */
    private void rebuildCountSection()
    {
        boolean fitLength = this.array != null && ArrayFitType.fromIndex(this.readIndex("fit_type", this.array.fitType)) == ArrayFitType.FIT_LENGTH;

        this.countSection.fields.removeAll();
        this.countSection.fields.add(UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_FIT_TYPE, this.fitType));

        if (fitLength)
        {
            this.countSection.fields.add(UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_LENGTH, this.length));
        }
        else
        {
            this.countSection.fields.add(UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_COUNT, this.count));
        }

        this.countSection.fields.add(this.shadows, this.propagate);
        this.relayoutInspector();
    }

    private float readFloat(String param, float stored)
    {
        return this.animatableSink != null ? this.animatableSink.readFloat(param, stored) : stored;
    }

    private boolean readBoolean(String param, boolean stored)
    {
        return this.animatableSink != null ? this.animatableSink.readBoolean(param, stored) : stored;
    }

    private String readText(String param, String stored)
    {
        return this.animatableSink != null ? this.animatableSink.readString(param, stored) : stored;
    }

    /** The index of an option (a number on the timeline, so a key can hold it). */
    private int readIndex(String param, ValueFloat stored)
    {
        return Math.round(this.readFloat(param, stored.get()));
    }

    /** Keys the index of an option at the playhead on a film, or stores it. */
    private void writeIndex(String param, int index, ValueFloat stored)
    {
        if (this.animatableSink != null)
        {
            this.animatableSink.writeFloat(param, index);
        }
        else
        {
            stored.set((float) index);
        }
    }

    /** Keys a text at the playhead on a film, or stores it. */
    private void writeText(String param, String text, ValueString stored)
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
