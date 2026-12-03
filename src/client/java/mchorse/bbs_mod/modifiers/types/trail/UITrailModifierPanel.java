package mchorse.bbs_mod.modifiers.types.trail;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.trail.TrailAnchor;
import mchorse.bbs_mod.modifiers.trail.TrailFreezeMode;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierModeRows;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierChoiceStrip;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.context.UIInterpolationContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.tooltips.InterpolationTooltip;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.interps.Interpolation;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Inspector for {@link TrailModifier}. Animatable parameters (delay, opacity,
 * freeze, interval, fade-in, reverse) go through the timeline sink when one is
 * mounted; the rest (copies, interpolation, anchor, shadows, copy
 * time) are plain stored values.
 */
public class UITrailModifierPanel extends UIModifierPanel
{
    public final UITrackpad copies;
    public final UIModifierChoiceStrip spacing;
    public final UITrackpad distance;
    public final UITrackpad breakDistance;
    public final UITrackpad lookback;
    public final UITrackpad timeDensity;
    public final UITrackpad transition;
    public final UITrackpad enabledTransition;
    public final UIButton entryCurve;
    public final UIButton exitCurve;
    public final UIToggle entryKeyed;
    public final UIToggle exitKeyed;
    public final UITrackpad delay;
    public final UITrackpad minOpacity;
    public final UIButton fadeCurve;
    public final UIToggle fadeKeyed;
    public final UITrackpad minDistance;
    public final UITrackpad distanceFade;
    public final UIToggle hideWhenStill;
    public final UIToggle separation;
    public final UIToggle limitLife;
    public final UITrackpad maxLife;
    public final UITrackpad lifeFade;
    public final UIToggle reverseOpacity;
    public final UIToggle freeze;
    public final UITrackpad freezeInterval;
    public final UIModifierChoiceStrip anchor;
    public final UIModifierChoiceStrip freezeMode;
    public final UIToggle shadows;
    public final UITrackpad fadeIn;
    public final UIToggle laterUseCopyTime;

    private TrailModifier trail;
    private UIElement delayRow;
    private UIElement freezeIntervalRow;
    private UIElement maxLifeRow;
    private UIElement lifeFadeRow;
    private UIElement anchorRow;
    private UIElement freezeModeRow;
    private final ModifierModeRows modeRows = new ModifierModeRows();
    private UIElement distanceRow;
    private UIElement breakRow;
    private UIElement lookbackRow;
    private UISection copiesSection;
    private UISection lifeSection;
    private UISection opacitySection;
    private UISection freezeSection;
    private UISection transitionSection;
    private UISection travelSection;

    public UITrailModifierPanel()
    {
        this.copies = new UITrackpad((v) ->
        {
            if (this.trail != null)
            {
                this.trail.copies.set(v.intValue());
            }
        });
        this.copies.limit(0D, 1000D).integer();
        this.copies.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_COPIES_TOOLTIP, Direction.BOTTOM);

        this.spacing = new UIModifierChoiceStrip((b) ->
        {
            if (this.trail != null)
            {
                this.trail.spacing.set(b.getValue());
                this.rebuildSpacingSections();
            }
        });
        this.spacing.option(Icons.TIME, UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SPACING_TIME);
        this.spacing.option(Icons.SCALE, UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SPACING_DISTANCE);
        this.spacing.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SPACING_TOOLTIP);

        this.distance = this.floatTrackpad("distance", (t, v) -> t.distance.set(v));
        this.distance.limit(0D);
        this.distance.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_DISTANCE_TOOLTIP, Direction.BOTTOM);

        this.breakDistance = new UITrackpad((v) ->
        {
            if (this.trail != null)
            {
                this.trail.breakDistance.set(v.floatValue());
            }
        });
        this.breakDistance.limit(0D);
        this.breakDistance.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_BREAK_DISTANCE_TOOLTIP, Direction.BOTTOM);

        this.lookback = new UITrackpad((v) ->
        {
            if (this.trail != null)
            {
                this.trail.lookback.set(v.floatValue());
            }
        });
        this.lookback.limit(0D);
        this.lookback.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_LOOKBACK_TOOLTIP, Direction.BOTTOM);

        this.timeDensity = this.floatTrackpad("time_density", (t, v) -> t.timeDensity.set(v));
        this.timeDensity.limit(0D, 100D);
        this.timeDensity.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_TIME_DENSITY_TOOLTIP, Direction.BOTTOM);

        this.transition = this.floatTrackpad("transition", (t, v) -> t.transition.set(v));
        this.transition.limit(0D);
        this.transition.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_TRANSITION_TOOLTIP, Direction.BOTTOM);

        this.enabledTransition = this.floatTrackpad("enabled_transition", (t, v) -> t.enabledTransition.set(v));
        this.enabledTransition.limit(0D);
        this.enabledTransition.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_ENABLED_TRANSITION_TOOLTIP, Direction.BOTTOM);

        this.entryCurve = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_TRANSITION_ENTRY, (b) -> this.editCurve(true));
        this.entryCurve.tooltip(new InterpolationTooltip(0F, 0.5F, () -> this.trail == null ? Interpolations.LINEAR : this.trail.transitionIn));
        this.exitCurve = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_TRANSITION_EXIT, (b) -> this.editCurve(false));
        this.exitCurve.tooltip(new InterpolationTooltip(0F, 0.5F, () -> this.trail == null ? Interpolations.LINEAR : this.trail.transitionOut));
        this.entryKeyed = new UIToggle(UIKeys.CAMERA_PANELS_KEYFRAMES, false, (b) ->
        {
            if (this.trail != null)
            {
                this.trail.transitionInKeyed.set(b.getValue());
            }
        });
        this.exitKeyed = new UIToggle(UIKeys.CAMERA_PANELS_KEYFRAMES, false, (b) ->
        {
            if (this.trail != null)
            {
                this.trail.transitionOutKeyed.set(b.getValue());
            }
        });

        this.delay = this.floatTrackpad("delay", (t, v) -> t.delay.set(v));
        this.delay.limit(0D);
        this.delay.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_DELAY_TOOLTIP, Direction.BOTTOM);

        this.minOpacity = this.floatTrackpad("min_opacity", (t, v) -> t.minOpacity.set(v));
        this.minOpacity.limit(0D, 1D);

        this.fadeCurve = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_INTERPOLATION, (b) -> this.editFade());
        this.fadeCurve.tooltip(new InterpolationTooltip(0F, 0.5F, () -> this.trail == null ? Interpolations.LINEAR : this.trail.fadeCurve));
        this.fadeKeyed = new UIToggle(UIKeys.CAMERA_PANELS_KEYFRAMES, false, (b) ->
        {
            if (this.trail != null)
            {
                this.trail.fadeCurveKeyed.set(b.getValue());
            }
        });

        this.minDistance = this.floatTrackpad("min_distance", (t, v) -> t.minDistance.set(v));
        this.minDistance.limit(0D);
        this.minDistance.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_MIN_DISTANCE_TOOLTIP, Direction.BOTTOM);

        this.distanceFade = this.floatTrackpad("distance_fade", (t, v) -> t.distanceFade.set(v));
        this.distanceFade.limit(0D);
        this.distanceFade.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_DISTANCE_FADE_TOOLTIP, Direction.BOTTOM);

        this.hideWhenStill = this.plainToggle(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_HIDE_WHEN_STILL, (t, v) -> t.hideWhenStill.set(v));
        this.hideWhenStill.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_HIDE_WHEN_STILL_TOOLTIP);

        this.limitLife = this.plainToggle(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_LIMIT_LIFE, (t, v) ->
        {
            t.limitLife.set(v);
            this.rebuildSpacingSections();
        });
        this.limitLife.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_LIMIT_LIFE_TOOLTIP);

        this.maxLife = new UITrackpad((v) ->
        {
            if (this.trail != null)
            {
                this.trail.maxLife.set(v.floatValue());
            }
        });
        this.maxLife.limit(0D);
        this.maxLife.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_LIMIT_LIFE_TOOLTIP, Direction.BOTTOM);

        this.lifeFade = new UITrackpad((v) ->
        {
            if (this.trail != null)
            {
                this.trail.lifeFade.set(v.floatValue());
            }
        });
        this.lifeFade.limit(0D);
        this.lifeFade.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_LIMIT_LIFE_TOOLTIP, Direction.BOTTOM);

        this.separation = this.plainToggle(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SEPARATION, (t, v) -> t.separation.set(v));
        this.separation.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SEPARATION_TOOLTIP);

        this.reverseOpacity = this.boolToggle(
            UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_REVERSE_OPACITY, "reverse_opacity", (t, v) -> t.reverseOpacity.set(v)
        );
        this.reverseOpacity.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_REVERSE_OPACITY_TOOLTIP);

        this.freeze = this.boolToggle(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_FREEZE, "freeze", (t, v) -> t.freeze.set(v));
        this.freeze.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_FREEZE_TOOLTIP);

        Consumer<UIToggle> writeFreeze = this.freeze.callback;

        /* The rows of the freeze follow the switch: written first, then laid out again */
        this.freeze.callback = (b) ->
        {
            writeFreeze.accept(b);
            this.rebuildSpacingSections();
        };

        this.freezeInterval = this.floatTrackpad("freeze_interval", (t, v) -> t.freezeInterval.set(v));
        this.freezeInterval.limit(0D);

        this.anchor = new UIModifierChoiceStrip((b) ->
        {
            if (this.trail != null)
            {
                this.trail.anchor.set(b.getValue());
            }
        });
        this.anchor.option(Icons.GLOBE, UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_ANCHOR_WORLD);
        this.anchor.option(Icons.MOVE_TO, UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_ANCHOR_FOLLOW_POSITION);
        this.anchor.option(Icons.REFRESH, UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_ANCHOR_FOLLOW_ROTATION);
        this.anchor.option(Icons.ALL_DIRECTIONS, UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_ANCHOR_FOLLOW_ALL);

        this.freezeMode = new UIModifierChoiceStrip((b) ->
        {
            if (this.trail != null)
            {
                this.trail.freezeMode.set(b.getValue());
            }
        });
        this.freezeMode.option(Icons.SNOWFLAKE, UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_FREEZE_MODE_FULL);
        this.freezeMode.option(Icons.MOVE_TO, UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_FREEZE_MODE_POSITION);
        this.freezeMode.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_FREEZE_MODE_TOOLTIP);

        this.shadows = this.plainToggle(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SHADOWS, (t, v) -> t.shadows.set(v));
        this.shadows.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SHADOWS_TOOLTIP);

        this.fadeIn = this.floatTrackpad("fade_in", (t, v) -> t.fadeIn.set(v));
        this.fadeIn.limit(0D);
        this.fadeIn.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_FADE_IN_TOOLTIP, Direction.BOTTOM);

        this.laterUseCopyTime = this.plainToggle(
            UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_LATER_COPY_TIME, (t, v) -> t.laterUseCopyTime.set(v)
        );
        this.laterUseCopyTime.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_LATER_COPY_TIME_TOOLTIP);

        this.mountLayout();
    }

    private UITrackpad floatTrackpad(String param, BiConsumer<TrailModifier, Float> write)
    {
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            if (this.trail == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeFloat(param, v.floatValue());
            }
            else
            {
                write.accept(this.trail, v.floatValue());
            }
        });

        this.wireAnimatableTrackpad(trackpad, param);

        return trackpad;
    }

    private UIToggle boolToggle(IKey label, String param, BiConsumer<TrailModifier, Boolean> write)
    {
        return this.keyedParams(new UIToggle(label, false, (b) ->
        {
            if (this.trail == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeBoolean(param, b.getValue());
            }
            else
            {
                write.accept(this.trail, b.getValue());
            }
        }), param);
    }

    private UIToggle plainToggle(IKey label, BiConsumer<TrailModifier, Boolean> write)
    {
        return new UIToggle(label, false, (b) ->
        {
            if (this.trail != null)
            {
                write.accept(this.trail, b.getValue());
            }
        });
    }

    @Override
    protected void addTypeControls()
    {
        this.delayRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_DELAY, this.delay);
        this.distanceRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_DISTANCE, this.distance);
        this.breakRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_BREAK_DISTANCE, this.breakDistance);
        this.lookbackRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_LOOKBACK, this.lookback);
        this.freezeIntervalRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_FREEZE_INTERVAL, this.freezeInterval);
        this.maxLifeRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_MAX_LIFE, this.maxLife);
        this.lifeFadeRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_LIFE_FADE, this.lifeFade);
        this.anchorRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_ANCHOR, this.anchor);
        this.freezeModeRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_FREEZE_MODE, this.freezeMode);

        this.copiesSection = UIModifierSections.section("trail.copies", UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SECTION_COPIES, true);
        this.lifeSection = UIModifierSections.section("trail.life", UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SECTION_LIFE, false);
        this.opacitySection = UIModifierSections.section(
            "trail.opacity", UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SECTION_OPACITY, true,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_MIN_OPACITY, this.minOpacity),
            UI.row(4, this.fadeCurve, this.fadeKeyed),
            this.reverseOpacity,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_FADE_IN, this.fadeIn)
        );
        this.travelSection = UIModifierSections.section(
            "trail.travel", UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SECTION_TRAVEL, false,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_MIN_DISTANCE, this.minDistance),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_DISTANCE_FADE, this.distanceFade),
            this.hideWhenStill,
            this.separation
        );
        this.freezeSection = UIModifierSections.section("trail.freeze", UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SECTION_FREEZE, true);
        this.transitionSection = UIModifierSections.section(
            "trail.transitions", UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SECTION_TRANSITIONS, false,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_TRANSITION, this.transition),
            UI.row(4, this.entryCurve, this.entryKeyed),
            UI.row(4, this.exitCurve, this.exitKeyed),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_ENABLED_TRANSITION, this.enabledTransition)
        );

        this.addTypeControl(this.copiesSection);
        this.addTypeControl(this.lifeSection);
        this.addTypeControl(this.opacitySection);
        this.addTypeControl(this.travelSection);
        this.addTypeControl(this.freezeSection);
        this.addTypeControl(this.transitionSection);
        this.rebuildSpacingSections();
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.trail = modifier instanceof TrailModifier ? (TrailModifier) modifier : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.trail == null)
        {
            return;
        }

        this.copies.setValue(this.trail.copies.get());
        this.delay.setValue(this.readFloat("delay", this.trail.delay.get()));
        this.minOpacity.setValue(this.readFloat("min_opacity", this.trail.minOpacity.get()));
        this.fadeKeyed.setValue(this.trail.fadeCurveKeyed.get());
        this.minDistance.setValue(this.readFloat("min_distance", this.trail.minDistance.get()));
        this.distanceFade.setValue(this.readFloat("distance_fade", this.trail.distanceFade.get()));
        this.hideWhenStill.setValue(this.trail.hideWhenStill.get());
        this.separation.setValue(this.trail.separation.get());
        this.limitLife.setValue(this.trail.limitLife.get());
        this.maxLife.setValue(this.trail.maxLife.get());
        this.lifeFade.setValue(this.trail.lifeFade.get());
        this.reverseOpacity.setValue(this.readBoolean("reverse_opacity", this.trail.reverseOpacity.get()));
        this.freeze.setValue(this.readBoolean("freeze", this.trail.freeze.get()));
        this.freezeInterval.setValue(this.readFloat("freeze_interval", this.trail.freezeInterval.get()));
        this.anchor.setValue(TrailAnchor.fromIndex(this.trail.anchor.get()).ordinal());
        this.freezeMode.setValue(TrailFreezeMode.fromIndex(this.trail.freezeMode.get()).ordinal());
        this.shadows.setValue(this.trail.shadows.get());
        this.fadeIn.setValue(this.readFloat("fade_in", this.trail.fadeIn.get()));
        this.laterUseCopyTime.setValue(this.trail.laterUseCopyTime.get());
        this.spacing.setValue(this.trail.spacing.get());
        this.transition.setValue(this.readFloat("transition", this.trail.transition.get()));
        this.enabledTransition.setValue(this.readFloat("enabled_transition", this.trail.enabledTransition.get()));
        this.entryKeyed.setValue(this.trail.transitionInKeyed.get());
        this.exitKeyed.setValue(this.trail.transitionOutKeyed.get());
        this.distance.setValue(this.readFloat("distance", this.trail.distance.get()));
        this.breakDistance.setValue(this.trail.breakDistance.get());
        this.lookback.setValue(this.trail.lookback.get());
        this.timeDensity.setValue(this.readFloat("time_density", this.trail.timeDensity.get()));
        this.rebuildSpacingSections();
    }

    private void editCurve(boolean entry)
    {
        if (this.trail != null)
        {
            this.openCurve(
                entry ? UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_TRANSITION_ENTRY : UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_TRANSITION_EXIT,
                entry ? this.trail.transitionIn : this.trail.transitionOut,
                entry ? this.trail.transitionInKeyed : this.trail.transitionOutKeyed,
                entry ? this.trail.transitionInChannel : this.trail.transitionOutChannel
            );
        }
    }

    private void editFade()
    {
        if (this.trail != null)
        {
            this.openCurve(
                UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_INTERPOLATION, this.trail.fadeCurve, this.trail.fadeCurveKeyed, this.trail.fadeCurveChannel
            );
        }
    }

    /** Opens the interpolation menu of a curve, or the keyframe editor when the curve is keyframed. */
    private void openCurve(IKey title, Interpolation interpolation, ValueBoolean keyed, KeyframeChannel<Double> channel)
    {
        UIContext context = this.getContext();

        if (context == null)
        {
            return;
        }

        if (!keyed.get())
        {
            context.replaceContextMenu(new UIInterpolationContextMenu(interpolation));

            return;
        }

        UITransitionCurvePanel panel = new UITransitionCurvePanel(title, channel);

        UIOverlay.addOverlay(context, panel, 420, 260);
        panel.fit();
    }

    /**
     * Time spacing shows the delay and the freeze interval; Distance spacing
     * shows the distance, the cut and the lookback instead. The rows of the
     * two groups that depend on it are put together again (a hidden row would
     * keep its room in the column).
     */
    private void rebuildSpacingSections()
    {
        boolean distanceMode = this.trail != null && this.trail.spacing.get() == 1;

        this.copiesSection.fields.removeAll();
        this.copiesSection.fields.add(UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_COPIES, this.copies));
        this.copiesSection.fields.add(UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SPACING, this.spacing));

        if (distanceMode)
        {
            this.copiesSection.fields.add(this.distanceRow, this.breakRow, this.lookbackRow);
        }
        else
        {
            this.copiesSection.fields.add(this.delayRow);
        }

        this.copiesSection.fields.add(
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_TIME_DENSITY, this.timeDensity),
            this.shadows,
            this.laterUseCopyTime
        );

        /* The life rows only with the stored switch on; the freeze rows with the keyed one (dimmed in a film, left out elsewhere) */
        this.lifeSection.fields.removeAll();
        this.lifeSection.fields.add(this.limitLife);

        if (this.limitLife.getValue())
        {
            this.lifeSection.fields.add(this.maxLifeRow, this.lifeFadeRow);
        }

        boolean frozen = this.freeze.getValue();
        boolean keyed = this.animatableSink != null;

        this.freezeSection.fields.removeAll();
        this.freezeSection.fields.add(this.freeze);

        if (frozen || keyed)
        {
            if (!distanceMode)
            {
                this.freezeSection.fields.add(this.freezeIntervalRow);
            }

            this.freezeSection.fields.add(this.anchorRow, this.freezeModeRow);
        }

        this.modeRows.dim(!frozen, this.freezeIntervalRow, this.anchorRow, this.freezeModeRow);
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
