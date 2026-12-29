package mchorse.bbs_mod.modifiers.types.motionlines;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.modifiers.adapter.FormCapabilitiesBuilder;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.motionlines.MotionLinesColor;
import mchorse.bbs_mod.modifiers.motionlines.MotionLinesModifier;
import mchorse.bbs_mod.modifiers.motionlines.MotionLinesVariables;
import mchorse.bbs_mod.modifiers.types.motion.MotionLimbValues;
import mchorse.bbs_mod.modifiers.types.motion.UIMotionModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierColorChannels;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierModeRows;
import mchorse.bbs_mod.modifiers.ui.panel.UIAxisRow;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierChoiceStrip;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/** The inspector of {@link MotionLinesModifier}: how many lines and how long, what they look like, and then the motion they follow. */
public class UIMotionLinesModifierPanel extends UIMotionModifierPanel
{
    private static final String START = "start_color_";
    private static final String END = "end_color_";
    private static final String SPREAD = "spread_";

    private final UITrackpad count;
    private final UITrackpad length;
    private final UITrackpad maxLength;
    private final UITrackpad lengthRandom;
    private final UITrackpad seed;
    private final UITrackpad width;
    private final UITrackpad taper;
    private final UITrackpad spreadX;
    private final UITrackpad spreadY;
    private final UITrackpad spreadZ;
    private final UITrackpad gap;
    private final UIColor startColor;
    private final UIColor endColor;
    private final UIModifierChoiceStrip colorSource;
    private final UIText noTexture = new UIText().text(MotionLinesLabels.own("no_texture")).color(Colors.ORANGE, true);
    private final UIToggle luminous;

    private final ModifierModeRows modeRows = new ModifierModeRows();
    private UISection colorSection;
    private UIElement[] colorRows;
    private MotionLinesModifier lines;
    private boolean filling;

    private static MotionLimbValues.Value colorValue(String prefix, String name)
    {
        return new MotionLimbValues.Value(MotionLinesLabels.own(name), MotionLinesLabels.tip(name), List.of(prefix + "r", prefix + "g", prefix + "b", prefix + "a"));
    }

    public UIMotionLinesModifierPanel()
    {
        this.count = this.number("count", (lines) -> lines.count).limit(0D, MotionLinesModifier.MAX_COUNT).integer();
        this.length = this.number("length", (lines) -> lines.length).limit(0D);
        this.maxLength = this.number("max_length", (lines) -> lines.maxLength).limit(0D);
        this.lengthRandom = this.number("length_random", (lines) -> lines.lengthRandom).limit(0D, 1D);
        this.seed = this.number("seed", (lines) -> lines.seed).limit(0D, MotionLinesModifier.MAX_SEED).integer();
        this.width = this.number("width", (lines) -> lines.width).limit(0D);
        this.taper = this.number("taper", (lines) -> lines.taper).limit(0D, 1D);
        this.spreadX = this.spread("x", (lines) -> lines.spreadX);
        this.spreadY = this.spread("y", (lines) -> lines.spreadY);
        this.spreadZ = this.spread("z", (lines) -> lines.spreadZ);
        this.gap = this.number("gap", (lines) -> lines.gap).limit(0D);
        this.startColor = this.picker(START, "start_color");
        this.endColor = this.picker(END, "end_color");

        this.colorSource = new UIModifierChoiceStrip((b) ->
        {
            if (this.lines != null)
            {
                this.lines.colorSource.set(MotionLinesColor.values()[b.getValue()].id);
                this.syncColors();
            }
        });
        this.colorSource.option(Icons.COLOR, MotionLinesLabels.own("color_own"));
        this.colorSource.option(Icons.IMAGE, MotionLinesLabels.own("color_texture"));
        this.colorSource.tooltip(MotionLinesLabels.tip("color_source"));

        this.luminous = new UIToggle(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_LUMINOUS, false, (b) ->
        {
            if (this.lines != null)
            {
                this.lines.luminous.set(b.getValue());
            }
        });
        this.luminous.tooltip(MotionLinesLabels.tip("luminous"));

        this.mountLayout();
    }

    private UITrackpad number(String param, Function<MotionLinesModifier, ValueFloat> value)
    {
        return this.number(param, value, param);
    }

    private UITrackpad spread(String axis, Function<MotionLinesModifier, ValueFloat> value)
    {
        return this.number(SPREAD + axis, value, "spread_axes").limit(0D);
    }

    private UITrackpad number(String param, Function<MotionLinesModifier, ValueFloat> value, String tip)
    {
        UITrackpad trackpad = this.keyedFloat(MotionLinesModifier.class, param, (lines, v) -> value.apply(lines).set(v));

        trackpad.tooltip(MotionLinesLabels.tip(tip), Direction.BOTTOM);

        return trackpad;
    }

    /** A color with its opacity, written as four keyed channels. */
    private UIColor picker(String prefix, String tip)
    {
        UIColor picker = new UIColor((argb) ->
        {
            if (!this.filling && this.lines != null)
            {
                this.oneStep(() -> this.channels(prefix).write(argb, this::write));
            }
        }).withAlpha();

        picker.picker.gesture(this::beginGesture, this::endGesture);
        picker.tooltip(MotionLinesLabels.tip(tip));
        this.keyedParams(picker, prefix + "r", prefix + "g", prefix + "b", prefix + "a");

        return picker;
    }

    private ModifierColorChannels channels(String prefix)
    {
        return prefix.equals(START)
            ? new ModifierColorChannels(prefix, this.lines.startColorR, this.lines.startColorG, this.lines.startColorB, this.lines.startColorA)
            : new ModifierColorChannels(prefix, this.lines.endColorR, this.lines.endColorG, this.lines.endColorB, this.lines.endColorA);
    }

    @Override
    protected String sectionPrefix()
    {
        return "motion_lines";
    }

    /** A color is one thing to mark, and four values; the spread is three. */
    @Override
    protected MotionLimbValues limbValues()
    {
        List<MotionLimbValues.Value> values = new ArrayList<>();

        for (ExposedVariable variable : MotionLinesVariables.LIMB.params())
        {
            if (variable.id().equals(SPREAD + "x"))
            {
                values.add(new MotionLimbValues.Value(MotionLinesLabels.own("spread"), MotionLinesLabels.tip("spread"), List.of(SPREAD + "x", SPREAD + "y", SPREAD + "z")));
            }
            else if (!variable.id().startsWith(START) && !variable.id().startsWith(END) && !variable.id().startsWith(SPREAD))
            {
                values.add(MotionLimbValues.Value.of(variable));
            }
        }

        /* How long they are is the first thing to change by limb, as the amount of a smear */
        values.sort(Comparator.comparing((value) -> !value.params().contains("length")));
        values.add(colorValue(START, "start_color"));
        values.add(colorValue(END, "end_color"));

        return new MotionLimbValues(MotionLinesLabels.own("by_limb_title"), MotionLinesLabels.own("by_limb_change"), values);
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section(
            "motion_lines.lines", MotionLinesLabels.own("section_lines"), true,
            this.row("count", this.count),
            this.row("length", this.length),
            this.row("max_length", this.maxLength),
            this.row("length_random", this.lengthRandom),
            this.row("seed", this.seed)
        ));
        this.addTypeControl(UIModifierSections.section(
            "motion_lines.shape", MotionLinesLabels.shape(), true,
            this.row("width", this.width),
            this.row("taper", this.taper),
            this.row("gap", this.gap),
            UI.label(MotionLinesLabels.own("spread")),
            new UIAxisRow(this.spreadX, this.spreadY, this.spreadZ)
        ));

        this.colorRows = new UIElement[] {
            UI.labelRow(MotionLinesLabels.own("start_color"), this.startColor),
            UI.labelRow(MotionLinesLabels.own("end_color"), this.endColor),
            UI.labelRow(MotionLinesLabels.own("color_source"), this.colorSource),
            this.noTexture,
            this.luminous
        };
        this.colorSection = UIModifierSections.section("motion_lines.colors", MotionLinesLabels.colors(), true, this.colorRows);
        this.addTypeControl(this.colorSection);

        super.addTypeControls();
    }

    private UIElement row(String param, UITrackpad trackpad)
    {
        return UI.labelRow(MotionLinesLabels.param(param), trackpad);
    }

    /** The notice is only there when the form has nothing to take the color from. */
    private void syncColors()
    {
        boolean missing = MotionLinesColor.fromId(this.lines.colorSource.get()) == MotionLinesColor.TEXTURE && this.hasNoColor();

        if (this.modeRows.layout(this.colorSection, this.colorRows, (row) -> missing || row != this.noTexture))
        {
            this.relayoutInspectorKeepingScroll();
        }
    }

    private boolean hasNoColor()
    {
        FormRenderer<?> renderer = this.form == null || !FormCapabilitiesBuilder.from(this.form).hasBody() ? null : FormUtilsClient.getRenderer(this.form);

        return renderer != null && renderer.averageColor() < 0;
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.lines = modifier instanceof MotionLinesModifier ? (MotionLinesModifier) modifier : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.lines == null)
        {
            return;
        }

        this.count.setValue(this.read("count", this.lines.count));
        this.length.setValue(this.read("length", this.lines.length));
        this.maxLength.setValue(this.read("max_length", this.lines.maxLength));
        this.lengthRandom.setValue(this.read("length_random", this.lines.lengthRandom));
        this.seed.setValue(this.read("seed", this.lines.seed));
        this.width.setValue(this.read("width", this.lines.width));
        this.taper.setValue(this.read("taper", this.lines.taper));
        this.spreadX.setValue(this.read("spread_x", this.lines.spreadX));
        this.spreadY.setValue(this.read("spread_y", this.lines.spreadY));
        this.spreadZ.setValue(this.read("spread_z", this.lines.spreadZ));
        this.gap.setValue(this.read("gap", this.lines.gap));
        this.colorSource.setValue(MotionLinesColor.fromId(this.lines.colorSource.get()).ordinal());
        this.luminous.setValue(this.lines.luminous.get());
        this.filling = true;

        try
        {
            this.startColor.setColor(this.channels(START).read(this::read));
            this.endColor.setColor(this.channels(END).read(this::read));
        }
        finally
        {
            this.filling = false;
        }

        this.syncColors();

        super.fillTypeFields();
    }
}
