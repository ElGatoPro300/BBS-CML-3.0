package mchorse.bbs_mod.modifiers.types.smear;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.renderers.FormGeometry;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.modifiers.adapter.FormCapabilitiesBuilder;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.smear.SmearCopies;
import mchorse.bbs_mod.modifiers.smear.SmearMode;
import mchorse.bbs_mod.modifiers.smear.SmearModifier;
import mchorse.bbs_mod.modifiers.types.motion.UIMotionModifierPanel;
import mchorse.bbs_mod.modifiers.types.variables.LimbRule;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierHeaderAction;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierModeRows;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierChoiceStrip;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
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
    private final UIButton copies = new UIButton(SmearCopiesMenu.label(false), (b) -> this.openCopies());
    private final UITrackpad amount;
    private final UITrackpad maxLength;
    private final UITrackpad lead;
    private final UITrackpad squash;
    private final UITrackpad entryTime;
    private final UIToggle stickBodyParts;
    private final UITrackpad noise;
    private final UITrackpad noiseScale;
    private final UITrackpad dissolve;
    private final UITrackpad dissolveStart;
    private final UITrackpad blockSize;
    private final UIText noDissolve = new UIText().text(SmearLabels.own("no_dissolve")).color(Colors.ORANGE, true);
    private final UITrackpad seed;

    private final ModifierModeRows modeRows = new ModifierModeRows();
    private UISection shapeSection;
    private UISection raggedSection;
    private UIElement[] shapeRows;
    private UIElement[] raggedRows;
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
        this.copies.tooltip(SmearLabels.own("copies_intro"));
        this.amount = this.number("amount", (smear) -> smear.amount).limit(0D);
        this.maxLength = this.number("max_length", (smear) -> smear.maxLength).limit(0D);
        this.lead = this.number("lead", (smear) -> smear.lead).limit(0D, 1D);
        this.squash = this.number("squash", (smear) -> smear.squash).limit(0D, 1D);
        this.entryTime = this.number("entry_time", (smear) -> smear.entryTime).limit(0D, SmearModifier.MAX_ENTRY);
        this.stickBodyParts = new UIToggle(SmearLabels.own("stick_body_parts"), false, (b) ->
        {
            if (this.smear != null)
            {
                this.smear.stickBodyParts.set(b.getValue());
            }
        });
        this.stickBodyParts.tooltip(SmearLabels.tip("stick_body_parts"), Direction.BOTTOM);
        this.noise = this.number("noise", (smear) -> smear.noise).limit(0D, 1D);
        this.noiseScale = this.number("noise_scale", (smear) -> smear.noiseScale).limit(SmearModifier.MIN_NOISE_SCALE);
        this.dissolve = this.number("dissolve", (smear) -> smear.dissolve).limit(0D, 1D);
        this.dissolveStart = this.number("dissolve_start", (smear) -> smear.dissolveStart).limit(0D, 1D);
        this.blockSize = this.number("block_size", (smear) -> smear.blockSize).limit(1D, SmearModifier.MAX_BLOCK_SIZE);
        this.seed = this.number("seed", (smear) -> smear.seed).limit(0D, SmearModifier.MAX_SEED).integer();

        this.mountLayout();
    }

    private UITrackpad number(String param, Function<SmearModifier, ValueFloat> value)
    {
        UITrackpad trackpad = this.keyedFloat(SmearModifier.class, param, (smear, v) -> value.apply(smear).set(v));

        trackpad.tooltip(SmearLabels.tip(param), Direction.BOTTOM);

        return trackpad;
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
        this.curvedRows = List.of(UI.labelRow(SmearLabels.own("noise"), this.noise), UI.labelRow(SmearLabels.own("noise_scale"), this.noiseScale));
        this.raggedRows = new UIElement[] {
            this.curvedRows.get(0),
            this.curvedRows.get(1),
            this.noDissolve,
            UI.labelRow(SmearLabels.own("dissolve"), this.dissolve),
            UI.labelRow(SmearLabels.own("dissolve_start"), this.dissolveStart),
            UI.labelRow(SmearLabels.blockSize(), this.blockSize),
            UI.labelRow(SmearLabels.seed(), this.seed)
        };
        this.raggedSection = UIModifierSections.section("smear.ragged", SmearLabels.own("ragged"), false, this.raggedRows);

        this.addTypeControl(this.copies);
        this.addTypeControl(this.shapeSection);
        super.addTypeControls();
        this.addTypeControl(this.raggedSection);
    }

    /** Without a stack to change there is no other modifier to make. It is lit while some limb has a value of its own made there. */
    @Override
    protected List<ModifierHeaderAction> createHeaderActions()
    {
        return this.stackEditor == null ? List.of() : List.of(new ModifierHeaderAction(
            Icons.LIMB, SmearLimbsMenu.label(), this::openLimbs, () -> this.smear != null && !LimbRule.of(this.smear, this.hostModifiers()).isEmpty()
        ));
    }

    /** Without a stack to change there is no other modifier to make. */
    @Override
    protected boolean showsTypeControl(UIElement element)
    {
        return element == this.copies ? this.stackEditor != null : super.showsTypeControl(element);
    }

    private void openLimbs(UIContext context)
    {
        if (this.smear != null)
        {
            SmearLimbsMenu.open(context, this.form, this.smear, this.hostModifiers(), this.hostKeys(), this.stackEditor);
        }
    }

    private void openCopies()
    {
        if (this.smear != null && this.stackEditor != null)
        {
            SmearCopiesMenu.change(this.getContext(), this.form, this.smear, this.hostModifiers(), this.hostKeys(), this.stackEditor);
        }
    }

    private ModifierKeyframeMaps hostKeys()
    {
        return this.animatableSink == null ? null : this.animatableSink.getMaps();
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

        boolean changed = this.modeRows.layout(this.shapeSection, this.shapeRows, (row) -> curved && noMesh || row != this.onlySimple);

        changed |= this.modeRows.layout(this.raggedSection, this.raggedRows, (row) -> (curved || !this.curvedRows.contains(row)) && (noMesh || row != this.noDissolve));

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

        this.copies.label = SmearCopiesMenu.label(SmearCopies.trailOf(this.smear, this.hostModifiers()) != null);
        this.mode.setValue(SmearMode.fromId(this.smear.mode.get()).ordinal());
        this.amount.setValue(this.read("amount", this.smear.amount));
        this.maxLength.setValue(this.read("max_length", this.smear.maxLength));
        this.lead.setValue(this.read("lead", this.smear.lead));
        this.squash.setValue(this.read("squash", this.smear.squash));
        this.entryTime.setValue(this.read("entry_time", this.smear.entryTime));
        this.stickBodyParts.setValue(this.smear.stickBodyParts.get());
        this.noise.setValue(this.read("noise", this.smear.noise));
        this.noiseScale.setValue(this.read("noise_scale", this.smear.noiseScale));
        this.dissolve.setValue(this.read("dissolve", this.smear.dissolve));
        this.dissolveStart.setValue(this.read("dissolve_start", this.smear.dissolveStart));
        this.blockSize.setValue(this.read("block_size", this.smear.blockSize));
        this.seed.setValue(this.read("seed", this.smear.seed));
        this.syncRows();

        super.fillTypeFields();
    }
}
