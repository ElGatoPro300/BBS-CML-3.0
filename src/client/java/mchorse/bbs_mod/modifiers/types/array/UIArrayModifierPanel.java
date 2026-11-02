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
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.context.UIInterpolationContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIAnchorKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.framework.tooltips.InterpolationTooltip;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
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

    private final UIButton objectButton = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_REPLAY_NONE, (b) -> this.pickObject());
    private final UIIcon objectClear = new UIIcon(Icons.CLOSE, (b) -> this.setObject(""));
    private final UICirculate objectMode = new UICirculate((b) ->
    {
        if (this.array != null)
        {
            this.array.objectMode.set(b.getValue());
            this.rebuildOffsetSection();
        }
    });
    private final UIButton memberButton = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT_MEMBER_NONE, (b) -> this.pickMember());
    private final UIIcon memberClear = new UIIcon(Icons.CLOSE, (b) -> this.setMember(""));

    private ArrayModifier array;
    private UISection countSection;
    private UISection offsetSection;

    public UIArrayModifierPanel()
    {
        this.fitType = new UICirculate((b) ->
        {
            if (this.array != null)
            {
                this.array.fitType.set(b.getValue());
                this.rebuildCountSection();
            }
        });
        this.fitType.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_FIT_FIXED);
        this.fitType.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_FIT_LENGTH);
        this.fitType.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_FIT_TYPE_TOOLTIP);

        this.count = new UITrackpad((v) ->
        {
            if (this.array != null)
            {
                this.array.count.set(v.intValue());
            }
        });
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

        this.space = new UICirculate((b) ->
        {
            if (this.array != null)
            {
                this.array.offsetSpace.set(b.getValue());
            }
        });
        this.space.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_SPACE_LOCAL);
        this.space.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_SPACE_WORLD);
        this.space.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_SPACE_TOOLTIP);

        this.delay = this.floatTrackpad("delay", (a, v) -> a.delay.set(v));
        this.delay.limit(0D);
        this.delay.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_DELAY_TOOLTIP, Direction.BOTTOM);

        this.delayPosition = this.plainToggle(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_DELAY_POSITION, (a, v) -> a.delayPosition.set(v));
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

        this.shadows = this.plainToggle(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SHADOWS, (a, v) -> a.shadows.set(v));
        this.shadows.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SHADOWS_TOOLTIP);

        this.propagate = this.plainToggle(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_PROPAGATE, (a, v) -> a.propagate.set(v));
        this.propagate.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_PROPAGATE_TOOLTIP);

        this.laterUseCopyTime = this.plainToggle(
            UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_LATER_COPY_TIME, (a, v) -> a.laterUseCopyTime.set(v)
        );
        this.laterUseCopyTime.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_LATER_COPY_TIME_TOOLTIP);

        this.objectButton.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT_TOOLTIP);
        this.objectClear.tooltip(UIKeys.GENERAL_REMOVE);
        this.objectMode.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT_MODE_FORM);
        this.objectMode.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT_MODE_MEMBERS);
        this.objectMode.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT_MODE_TOOLTIP);
        this.memberClear.tooltip(UIKeys.GENERAL_REMOVE);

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

        this.wireAnimatableTrackpad(trackpad);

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

    private UIToggle plainToggle(IKey label, BiConsumer<ArrayModifier, Boolean> write)
    {
        return new UIToggle(label, false, (b) ->
        {
            if (this.array != null)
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

        this.fitType.setValue(ArrayFitType.fromIndex(this.array.fitType.get()).ordinal());
        this.count.setValue(this.array.count.get());
        this.length.setValue(this.readFloat("length", this.array.length.get()));
        this.relativeX.setValue(this.readFloat("relative_x", this.array.relativeX.get()));
        this.relativeY.setValue(this.readFloat("relative_y", this.array.relativeY.get()));
        this.relativeZ.setValue(this.readFloat("relative_z", this.array.relativeZ.get()));
        this.constantX.setValue(this.readFloat("constant_x", this.array.constantX.get()));
        this.constantY.setValue(this.readFloat("constant_y", this.array.constantY.get()));
        this.constantZ.setValue(this.readFloat("constant_z", this.array.constantZ.get()));
        this.space.setValue(ArraySpace.fromIndex(this.array.offsetSpace.get()).ordinal());
        this.delay.setValue(this.readFloat("delay", this.array.delay.get()));
        this.delayPosition.setValue(this.array.delayPosition.get());
        this.minOpacity.setValue(this.readFloat("min_opacity", this.array.minOpacity.get()));
        this.reverseOpacity.setValue(this.readBoolean("reverse_opacity", this.array.reverseOpacity.get()));
        this.fadeIn.setValue(this.readFloat("fade_in", this.array.fadeIn.get()));
        this.shadows.setValue(this.array.shadows.get());
        this.propagate.setValue(this.array.propagate.get());
        this.laterUseCopyTime.setValue(this.array.laterUseCopyTime.get());
        this.rebuildCountSection();
        this.rebuildOffsetSection();
    }

    /** Lists the replays of the film to choose the offset object. */
    private void pickObject()
    {
        ReplayChoice.open(this.getContext(), ReplayChoice.filmOf(this.getContext()), this::setObject);
    }

    private void setObject(String uid)
    {
        if (this.array != null)
        {
            this.array.objectReplay.set(uid);
            this.array.objectMember.set("");
            this.rebuildOffsetSection();
        }
    }

    /** Lists the limbs and body parts of the form of the chosen replay, in one tree where only one can be picked. */
    private void pickMember()
    {
        Film film = ReplayChoice.filmOf(this.getContext());
        Replay replay = this.array == null ? null : ReplayChoice.find(film, this.array.objectReplay.get());

        if (replay != null)
        {
            UIAnchorKeyframeFactory.displayAttachments(
                ReplayChoice.panelOf(this.getContext()), film.replays.getList().indexOf(replay), this.array.objectMember.get(), this::setMember
            );
        }
    }

    private void setMember(String path)
    {
        if (this.array != null)
        {
            this.array.objectMember.set(path);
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
        String uid = this.array == null ? "" : this.array.objectReplay.get();

        this.offsetSection.fields.removeAll();
        this.offsetSection.fields.add(
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_SPACE, this.space),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_RELATIVE, UI.row(4, this.relativeX, this.relativeY, this.relativeZ)),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_CONSTANT, UI.row(4, this.constantX, this.constantY, this.constantZ))
        );

        if (film != null)
        {
            this.objectButton.label = ReplayChoice.label(film, uid);

            if (!uid.isEmpty() && ReplayChoice.find(film, uid) == null)
            {
                this.offsetSection.fields.add(new UIText().text(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT_MISSING).color(Colors.ORANGE, true));
            }

            this.offsetSection.fields.add(UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT, UI.row(4, this.objectButton, this.objectClear)));

            if (!uid.isEmpty())
            {
                this.objectMode.setValue(ArrayObjectMode.fromIndex(this.array.objectMode.get()).ordinal());
                this.offsetSection.fields.add(UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT_MODE, this.objectMode));

                if (ArrayObjectMode.fromIndex(this.array.objectMode.get()) == ArrayObjectMode.MEMBERS)
                {
                    String member = this.array.objectMember.get();

                    this.memberButton.label = member.isEmpty() ? UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT_MEMBER_NONE : IKey.constant(member);
                    this.offsetSection.fields.add(UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT_MEMBER, UI.row(4, this.memberButton, this.memberClear)));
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
        boolean fitLength = this.array != null && ArrayFitType.fromIndex(this.array.fitType.get()) == ArrayFitType.FIT_LENGTH;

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
}
