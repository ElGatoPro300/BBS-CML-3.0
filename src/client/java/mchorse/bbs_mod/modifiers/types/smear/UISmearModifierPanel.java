package mchorse.bbs_mod.modifiers.types.smear;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.renderers.FormGeometry;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.adapter.FormCapabilitiesBuilder;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.motion.MotionTolerance;
import mchorse.bbs_mod.modifiers.smear.SmearCopies;
import mchorse.bbs_mod.modifiers.smear.SmearMode;
import mchorse.bbs_mod.modifiers.smear.SmearModifier;
import mchorse.bbs_mod.modifiers.smear.SmearVariables;
import mchorse.bbs_mod.modifiers.types.motion.MotionLabels;
import mchorse.bbs_mod.modifiers.types.motion.MotionLimbValues;
import mchorse.bbs_mod.modifiers.types.motion.UIMotionModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierModeRows;
import mchorse.bbs_mod.modifiers.ui.panel.UIAxisRow;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierChoiceStrip;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Function;

/** The inspector of {@link SmearModifier}: how it is stretched, and then the motion it follows. */
public class UISmearModifierPanel extends UIMotionModifierPanel
{
    /** What a form cannot do because of the kind it is of, or because of how big it is. */
    private enum Rigid
    {
        KIND, SIZE
    }

    private final UIModifierChoiceStrip mode;
    private final UIText onlySimple = new UIText().text(SmearLabels.own("only_simple")).color(Colors.ORANGE, true);
    /** Only for a smear whose copies are of a Trail made with that menu. */
    private final UIButton copiesApart = new UIButton(SmearCopiesMenu.label(), (b) -> this.openCopiesApart());
    private final UITrackpad copies;
    private final UITrackpad copyReach;
    private final UITrackpad copyOpacity;
    private final UITrackpad copyScaleX;
    private final UITrackpad copyScaleY;
    private final UITrackpad copyScaleZ;
    private final UITrackpad copyDissolve;
    private final UITrackpad copyMaxSeparation;
    private final UIText noCopyDissolve = new UIText().color(Colors.ORANGE, true);
    private final UIButton copyLimbs = new UIButton(SmearLabels.own("copy_limbs_same"), (b) -> this.openCopyLimbs());
    private final UIToggle copyHideStill;
    private final UIToggle copyOwnTolerance;
    private final UIModifierChoiceStrip copyToleranceBy;
    private final UITrackpad copyMinSpeed;
    private final UITrackpad copySpeedFade;
    private final UITrackpad copyMinTurn;
    private final UITrackpad copyTurnFade;
    private final UIToggle copyShadows;
    private final UITrackpad amount;
    private final UITrackpad maxLength;
    private final UITrackpad lead;
    private final UITrackpad squash;
    private final UITrackpad entryTime;
    private final UIToggle stickBodyParts;
    private final UITrackpad noise;
    private final UITrackpad noiseScaleX;
    private final UITrackpad noiseScaleY;
    private final UITrackpad noiseScaleZ;
    private final UITrackpad dissolve;
    private final UITrackpad dissolveStart;
    private final UITrackpad blockSize;
    private final UIText noDissolve = new UIText().text(SmearLabels.own("no_dissolve")).color(Colors.ORANGE, true);
    private final UITrackpad seed;
    private final UISmearPatternRows pattern;
    private final UIToggle autoStagger;

    private final ModifierModeRows modeRows = new ModifierModeRows();
    private UISection shapeSection;
    private UISection raggedSection;
    private UISection copiesSection;
    private UIElement[] shapeRows;
    private UIElement[] raggedRows;
    private UIElement[] copiesRows;
    private UIElement copyToleranceByRow;
    private List<UIElement> copySpeedRows;
    private List<UIElement> copyTurnRows;
    /** The ones that only do something in the Curved mode. */
    private List<UIElement> curvedRows;
    private SmearModifier smear;

    /**
     * Why the faces of a form cannot be cut nor moved point by point.
     *
     * @return {@code null} when they can, or when it is not known
     */
    private static Rigid rigidOf(Form form)
    {
        /* One with no body is not stretched at all: only what hangs from it is */
        if (form == null || form instanceof ModelForm || form instanceof MobForm || !FormCapabilitiesBuilder.from(form).hasBody())
        {
            return null;
        }

        FormRenderer renderer = FormUtilsClient.getRenderer(form);
        int faces = renderer == null ? 0 : renderer.faceCount();

        if (faces <= 0)
        {
            /* Neither does a structure that is not there */
            return form instanceof StructureForm ? null : Rigid.KIND;
        }

        return FormGeometry.isTooBig(faces) ? Rigid.SIZE : null;
    }

    public UISmearModifierPanel()
    {
        this.mode = new UIModifierChoiceStrip((b) ->
        {
            if (this.smear != null)
            {
                this.smear.mode.set(SmearMode.values()[b.getValue()].id);
                this.syncRows();
            }
        });
        this.mode.option(Icons.LINE, SmearLabels.own("mode_simple"));
        this.mode.option(Icons.ARC, SmearLabels.own("mode_curved"));
        this.mode.tooltip(SmearLabels.tip("mode"));
        this.copiesApart.tooltip(SmearLabels.own("copies_intro"));
        this.copies = new UITrackpad((v) ->
        {
            if (this.smear != null)
            {
                this.smear.copies.set(v.intValue());
                this.syncRows();
            }
        });
        this.copies.limit(0D, 1000D, true).withoutSlider();
        this.copies.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_COPIES_TOOLTIP);
        this.copyReach = this.number("copy_reach", (smear) -> smear.copyReach).limit(0D);
        this.copyOpacity = this.number("copy_opacity", (smear) -> smear.copyOpacity).limit(0D, 1D);
        this.copyScaleX = this.copySize("x", (smear) -> smear.copyScaleX);
        this.copyScaleY = this.copySize("y", (smear) -> smear.copyScaleY);
        this.copyScaleZ = this.copySize("z", (smear) -> smear.copyScaleZ);
        this.copyDissolve = this.number("copy_dissolve", (smear) -> smear.copyDissolve).limit(0D, 1D);
        this.copyMaxSeparation = this.number("copy_max_separation", (smear) -> smear.copyMaxSeparation).limit(0D);
        this.copyLimbs.tooltip(SmearLabels.own("copy_limbs_intro"));
        this.copyHideStill = this.stored(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_HIDE_WHEN_STILL, (smear) -> smear.copyHideStill, this::syncRows);
        this.copyHideStill.tooltip(SmearLabels.tip("copy_hide_still"), Direction.BOTTOM);
        this.copyOwnTolerance = this.stored(SmearLabels.own("copies_own_tolerance"), (smear) -> smear.copyOwnTolerance, this::syncRows);
        this.copyOwnTolerance.tooltip(SmearLabels.tip("copy_own_tolerance"), Direction.BOTTOM);
        this.copyToleranceBy = this.toleranceStrip((motion) -> ((SmearModifier) motion).copyToleranceBy, this::syncRows);
        this.copyMinSpeed = this.copyTolerance("min_speed", (smear) -> smear.copyMinSpeed, MotionLabels.tip("min_speed")).limit(0D);
        this.copySpeedFade = this.copyTolerance("speed_fade", (smear) -> smear.copySpeedFade, SmearLabels.tip("copy_speed_fade")).limit(0D);
        this.copyMinTurn = this.copyTolerance("min_turn", (smear) -> smear.copyMinTurn, MotionLabels.tip("min_turn")).limit(0D, 360D);
        this.copyTurnFade = this.copyTolerance("turn_fade", (smear) -> smear.copyTurnFade, SmearLabels.tip("copy_turn_fade")).limit(0D, 360D);
        this.copyShadows = this.stored(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SHADOWS, (smear) -> smear.copyShadows, () -> {});
        this.copyShadows.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SHADOWS_TOOLTIP);
        this.amount = this.number("amount", (smear) -> smear.amount).limit(0D);
        this.maxLength = this.number("max_length", (smear) -> smear.maxLength).limit(0D);
        this.lead = this.number("lead", (smear) -> smear.lead).limit(0D, 1D);
        this.squash = this.number("squash", (smear) -> smear.squash).limit(0D, 1D);
        this.entryTime = this.number("entry_time", (smear) -> smear.entryTime).limit(0D, SmearModifier.MAX_ENTRY);
        this.stickBodyParts = this.stored(SmearLabels.own("stick_body_parts"), (smear) -> smear.stickBodyParts, () -> {});
        this.stickBodyParts.tooltip(SmearLabels.tip("stick_body_parts"), Direction.BOTTOM);
        this.noise = this.number("noise", (smear) -> smear.noise).limit(0D, 1D);
        this.noiseScaleX = this.noiseSize("x", (smear) -> smear.noiseScaleX);
        this.noiseScaleY = this.noiseSize("y", (smear) -> smear.noiseScaleY);
        this.noiseScaleZ = this.noiseSize("z", (smear) -> smear.noiseScaleZ);
        this.dissolve = this.number("dissolve", (smear) -> smear.dissolve).limit(0D, 1D);
        this.dissolveStart = this.number("dissolve_start", (smear) -> smear.dissolveStart).limit(0D, 1D);
        this.blockSize = this.number("block_size", (smear) -> smear.blockSize).limit(1D, SmearModifier.MAX_BLOCK_SIZE);
        this.seed = this.number("seed", (smear) -> smear.seed).limit(0D, SmearModifier.MAX_SEED).integer();
        this.pattern = new UISmearPatternRows((param, tip) -> this.number(param, (smear) -> (ValueFloat) smear.get(param), tip));
        this.autoStagger = this.stored(SmearLabels.own("dissolve_auto_stagger"), (smear) -> smear.dissolveAutoStagger, this::syncRows);
        this.autoStagger.tooltip(SmearLabels.tip("dissolve_auto_stagger"), Direction.BOTTOM);

        this.mountLayout();
    }

    private UITrackpad number(String param, Function<SmearModifier, ValueFloat> value)
    {
        return this.number(param, value, SmearLabels.tip(param));
    }

    private UITrackpad noiseSize(String axis, Function<SmearModifier, ValueFloat> value)
    {
        return this.number("noise_scale_" + axis, value, SmearLabels.tip("noise_scale_axes")).limit(SmearModifier.MIN_NOISE_SCALE);
    }

    private UITrackpad copySize(String axis, Function<SmearModifier, ValueFloat> value)
    {
        return this.number("copy_scale_" + axis, value, SmearLabels.tip("copy_scale_axes")).limit(0D);
    }

    /** A value of the tolerance of the copies. */
    private UITrackpad copyTolerance(String param, Function<SmearModifier, ValueFloat> value, IKey tip)
    {
        return this.number("copy_" + param, value, tip);
    }

    private UITrackpad number(String param, Function<SmearModifier, ValueFloat> value, IKey tip)
    {
        UITrackpad trackpad = this.keyedFloat(SmearModifier.class, param, (smear, v) -> value.apply(smear).set(v));

        trackpad.tooltip(tip, Direction.BOTTOM);

        return trackpad;
    }

    /** A switch that is stored and not keyed. */
    private UIToggle stored(IKey label, Function<SmearModifier, ValueBoolean> value, Runnable after)
    {
        return new UIToggle(label, false, (b) ->
        {
            if (this.smear != null)
            {
                value.apply(this.smear).set(b.getValue());
                after.run();
            }
        });
    }

    @Override
    protected String sectionPrefix()
    {
        return "smear";
    }

    @Override
    protected void addTypeControls()
    {
        this.shapeRows = new UIElement[] {
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_MODE, this.mode),
            this.onlySimple,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_AMOUNT, this.amount),
            UI.labelRow(SmearLabels.own("max_length"), this.maxLength),
            UI.labelRow(SmearLabels.own("lead"), this.lead),
            UI.labelRow(SmearLabels.own("squash"), this.squash),
            UI.labelRow(SmearLabels.own("entry_time"), this.entryTime),
            this.stickBodyParts
        };
        this.shapeSection = UIModifierSections.section("smear.shape", L10n.lang("bbs.ui.camera.panels.effects.subgroup.shape"), true, this.shapeRows);
        this.curvedRows = List.of(
            UI.labelRow(SmearLabels.own("noise"), this.noise),
            UI.label(SmearLabels.own("noise_scale")),
            new UIAxisRow(this.noiseScaleX, this.noiseScaleY, this.noiseScaleZ)
        );
        this.raggedRows = new UIElement[] {
            this.curvedRows.get(0),
            this.curvedRows.get(1),
            this.curvedRows.get(2),
            this.noDissolve,
            UI.labelRow(SmearLabels.own("dissolve"), this.dissolve),
            UI.labelRow(SmearLabels.own("dissolve_start"), this.dissolveStart),
            UI.labelRow(SmearLabels.blockSize(), this.blockSize),
            UI.labelRow(SmearLabels.seed(), this.seed),
            this.pattern.grid().get(0),
            this.pattern.grid().get(1),
            this.pattern.grid().get(2),
            this.pattern.grid().get(3),
            this.autoStagger,
            this.pattern.stagger().get(0),
            this.pattern.stagger().get(1)
        };
        this.raggedSection = UIModifierSections.section("smear.ragged", SmearLabels.own("ragged"), false, this.raggedRows);

        this.copySpeedRows = List.of(UI.labelRow(MotionLabels.own("min_speed"), this.copyMinSpeed), UI.labelRow(MotionLabels.own("speed_fade"), this.copySpeedFade));
        this.copyTurnRows = List.of(UI.labelRow(MotionLabels.own("min_turn"), this.copyMinTurn), UI.labelRow(MotionLabels.own("turn_fade"), this.copyTurnFade));
        this.copyToleranceByRow = UI.labelRow(MotionLabels.own("tolerance_by"), this.copyToleranceBy);
        this.copiesRows = new UIElement[] {
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_COPIES, this.copies),
            UI.labelRow(SmearLabels.own("copies_reach"), this.copyReach),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_MAX_SEPARATION, this.copyMaxSeparation),
            UI.labelRow(SmearLabels.own("copies_opacity"), this.copyOpacity),
            UI.label(SmearLabels.own("copies_scale")),
            new UIAxisRow(this.copyScaleX, this.copyScaleY, this.copyScaleZ),
            UI.labelRow(SmearLabels.own("copies_dissolve"), this.copyDissolve),
            this.noCopyDissolve,
            this.copyLimbs,
            this.copyHideStill,
            this.copyOwnTolerance,
            this.copyToleranceByRow,
            this.copySpeedRows.get(0),
            this.copySpeedRows.get(1),
            this.copyTurnRows.get(0),
            this.copyTurnRows.get(1),
            this.copyShadows
        };
        this.copiesSection = UIModifierSections.section("smear.copies", UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SECTION_COPIES, true, this.copiesRows);

        this.addTypeControl(this.copiesApart);
        this.addTypeControl(this.shapeSection);
        this.addTypeControl(this.copiesSection);
        super.addTypeControls();
        this.addTypeControl(this.raggedSection);
    }

    @Override
    protected MotionLimbValues limbValues()
    {
        return new MotionLimbValues(SmearLabels.own("by_limb_title"), SmearLabels.own("by_limb_change"), SmearVariables.LIMB.params().stream().map(MotionLimbValues.Value::of).toList());
    }

    /** Without a stack to change there is no other modifier to change. */
    @Override
    protected boolean showsTypeControl(UIElement element)
    {
        return element == this.copiesApart
            ? this.stackEditor != null && this.smear != null && SmearCopies.trailOf(this.smear, this.hostModifiers()) != null
            : super.showsTypeControl(element);
    }

    private void openCopiesApart()
    {
        if (this.smear != null && this.stackEditor != null)
        {
            SmearCopiesMenu.change(this.getContext(), this.form, this.smear, this.hostModifiers(), this.hostKeys(), this.stackEditor);
        }
    }

    private void openCopyLimbs()
    {
        SmearModifier smear = this.smear;

        if (smear == null || this.form == null)
        {
            return;
        }

        UIOverlay.addOverlay(this.getContext(), new UISmearCopyLimbsOverlayPanel(this.form, smear.copyLimbs.get(), (limbs) ->
        {
            smear.copyLimbs.set(limbs);
            this.syncCopyLimbs();
        }), UISmearCopyLimbsOverlayPanel.WIDTH, UISmearCopyLimbsOverlayPanel.HEIGHT);
    }

    private void syncCopyLimbs()
    {
        int own = this.smear.copyLimbs.get().size();

        this.copyLimbs.label = own == 0 ? SmearLabels.own("copy_limbs_same") : SmearLabels.own("copy_limbs_own").format(own);
    }

    /** With none there is nothing to say about them, and with a direction by hand they are not apart in time. */
    private boolean showsCopiesRow(UIElement row, boolean noMesh)
    {
        if (row == this.copiesRows[0] || this.smear.copies.get() == 0)
        {
            return row == this.copiesRows[0];
        }

        if (row == this.copyOwnTolerance)
        {
            return this.smear.copyHideStill.get() && !this.smear.manual.get();
        }

        MotionTolerance.By by = MotionTolerance.By.fromId(this.smear.copyToleranceBy.get());

        if (row == this.copyToleranceByRow || this.copySpeedRows.contains(row) || this.copyTurnRows.contains(row))
        {
            return this.smear.usesCopyTolerance() && (by.usesSpeed() || !this.copySpeedRows.contains(row)) && (by.usesTurn() || !this.copyTurnRows.contains(row));
        }

        boolean inTime = row == this.copiesRows[1] || row == this.copiesRows[2] || row == this.copyHideStill;

        return row == this.noCopyDissolve ? noMesh : !(inTime && this.smear.manual.get());
    }

    private boolean showsRaggedRow(UIElement row, boolean curved, boolean noMesh)
    {
        if (this.pattern.stagger().contains(row))
        {
            return this.smear != null && !this.smear.dissolveAutoStagger.get();
        }

        return row == this.noDissolve ? noMesh : curved || !this.curvedRows.contains(row);
    }

    @Override
    protected void syncTypeRows()
    {
        this.syncRows();
    }

    private boolean isCurved()
    {
        return this.smear != null && SmearMode.fromId(this.smear.mode.get()) == SmearMode.CURVED;
    }

    private void syncRows()
    {
        boolean curved = this.isCurved();
        Rigid rigid = rigidOf(this.form);
        boolean noMesh = rigid != null;

        this.onlySimple.text(SmearLabels.own(rigid == Rigid.SIZE ? "too_big" : "only_simple"));
        this.noDissolve.text(SmearLabels.own(rigid == Rigid.SIZE ? "too_big" : "no_dissolve"));
        this.noCopyDissolve.text(SmearLabels.own(rigid == Rigid.SIZE ? "too_big" : "no_dissolve"));

        boolean changed = this.modeRows.layout(this.shapeSection, this.shapeRows, (row) -> curved && noMesh || row != this.onlySimple);

        changed |= this.modeRows.layout(this.raggedSection, this.raggedRows, (row) -> this.showsRaggedRow(row, curved, noMesh));
        changed |= this.modeRows.layout(this.copiesSection, this.copiesRows, (row) -> this.showsCopiesRow(row, noMesh));

        if (changed)
        {
            this.relayoutInspectorKeepingScroll();
        }
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.smear = modifier instanceof SmearModifier ? (SmearModifier) modifier : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.smear == null)
        {
            return;
        }

        this.mode.setValue(SmearMode.fromId(this.smear.mode.get()).ordinal());
        this.amount.setValue(this.read("amount", this.smear.amount));
        this.maxLength.setValue(this.read("max_length", this.smear.maxLength));
        this.lead.setValue(this.read("lead", this.smear.lead));
        this.squash.setValue(this.read("squash", this.smear.squash));
        this.entryTime.setValue(this.read("entry_time", this.smear.entryTime));
        this.stickBodyParts.setValue(this.smear.stickBodyParts.get());
        this.copies.setValue(this.smear.copies.get());
        this.copyReach.setValue(this.read("copy_reach", this.smear.copyReach));
        this.copyOpacity.setValue(this.read("copy_opacity", this.smear.copyOpacity));
        this.copyScaleX.setValue(this.read("copy_scale_x", this.smear.copyScaleX));
        this.copyScaleY.setValue(this.read("copy_scale_y", this.smear.copyScaleY));
        this.copyScaleZ.setValue(this.read("copy_scale_z", this.smear.copyScaleZ));
        this.copyDissolve.setValue(this.read("copy_dissolve", this.smear.copyDissolve));
        this.copyMaxSeparation.setValue(this.read("copy_max_separation", this.smear.copyMaxSeparation));
        this.copyHideStill.setValue(this.smear.copyHideStill.get());
        this.copyOwnTolerance.setValue(this.smear.copyOwnTolerance.get());
        this.copyToleranceBy.setValue(MotionTolerance.By.fromId(this.smear.copyToleranceBy.get()).ordinal());
        this.copyMinSpeed.setValue(this.read("copy_min_speed", this.smear.copyMinSpeed));
        this.copySpeedFade.setValue(this.read("copy_speed_fade", this.smear.copySpeedFade));
        this.copyMinTurn.setValue(this.read("copy_min_turn", this.smear.copyMinTurn));
        this.copyTurnFade.setValue(this.read("copy_turn_fade", this.smear.copyTurnFade));
        this.copyShadows.setValue(this.smear.copyShadows.get());
        this.syncCopyLimbs();
        this.noise.setValue(this.read("noise", this.smear.noise));
        this.noiseScaleX.setValue(this.read("noise_scale_x", this.smear.noiseScaleX));
        this.noiseScaleY.setValue(this.read("noise_scale_y", this.smear.noiseScaleY));
        this.noiseScaleZ.setValue(this.read("noise_scale_z", this.smear.noiseScaleZ));
        this.dissolve.setValue(this.read("dissolve", this.smear.dissolve));
        this.dissolveStart.setValue(this.read("dissolve_start", this.smear.dissolveStart));
        this.blockSize.setValue(this.read("block_size", this.smear.blockSize));
        this.seed.setValue(this.read("seed", this.smear.seed));
        this.pattern.fill((param) -> this.read(param, (ValueFloat) this.smear.get(param)));
        this.autoStagger.setValue(this.smear.dissolveAutoStagger.get());
        this.syncRows();

        super.fillTypeFields();
    }
}
