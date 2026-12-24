package mchorse.bbs_mod.modifiers.types.outline;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.outline.OutlineColorMode;
import mchorse.bbs_mod.modifiers.outline.OutlineModifier;
import mchorse.bbs_mod.modifiers.outline.OutlineStyle;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;
import mchorse.bbs_mod.modifiers.outlinepercube.OutlinePerCube;
import mchorse.bbs_mod.modifiers.types.outlinegradient.UIOutlineGradientColors;
import mchorse.bbs_mod.modifiers.types.outlinepercube.UIOutlinePerCube;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierModeRows;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierChoiceStrip;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierAnimatableSink;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

import java.util.List;
import java.util.function.Consumer;

/**
 * Inspector for {@link OutlineModifier}: the color mode (a plain color, the animated rainbow or the custom gradient), color, thickness, the rainbow
 * and the gradient. In a film or an animation state the
 * values are keyed through the animatable sink; in the form editor they are stored on the modifier.
 */
public class UIOutlineModifierPanel extends UIModifierPanel
{
    /** The ids of the choices of the selector, in order: the labels reuse the ones of the Geometry outline. */
    private static final String[] MODES = {"solid", "rainbow", "gradient"};
    private static final Icon[] MODE_ICONS = {Icons.COLOR, Icons.SPHERE, Icons.FADING};

    public final UIColor color;
    public final UITrackpad thickness;
    public final UIModifierChoiceStrip mode;
    public final UIOutlinePerCube perCube;
    /** What else has a line of its own around the cubes. Stored on the modifier in a film too. */
    public final UIToggle cubeLayers;
    public final UIToggle cubeFillers;
    public final UITrackpad gradientScale;
    public final UITrackpad gradientAngle;
    public final UITrackpad gradientOffset;
    public final UITrackpad rainbowSpeed;
    public final UITrackpad rainbowScale;
    public final UIToggle deterministic;

    private final UIOutlineGradientColors gradientColors;
    private final ModifierModeRows modeRows = new ModifierModeRows();

    private UISection styleSection;
    private UISection gradientSection;
    private UIElement[] styleRows;
    private UIElement colorRow;
    private UIElement[] rainbowRows;
    private boolean gradientShown;

    private OutlineModifier outline;
    private boolean suppressColorSync;
    private boolean suppressModeSync;

    public UIOutlineModifierPanel()
    {
        this.color = new UIColor((c) -> this.writeColor(c)).withAlpha();
        this.color.picker.gesture(this::beginGesture, this::endGesture);
        this.color.direction(Direction.LEFT);

        this.thickness = this.keyedFloat(OutlineModifier.class, "thickness", (m, v) -> m.thickness.set(v));
        this.thickness.limit(0D, OutlineStyle.MAX_THICKNESS);

        this.perCube = new UIOutlinePerCube(
            (stored) -> this.keyedFloat(OutlineModifier.class, OutlinePerCube.PARAM, (m, v) -> stored.accept(v)),
            (stored) -> this.read(OutlinePerCube.PARAM, stored),
            () -> this.animatableSink,
            this::refreshModeRows
        );
        this.cubeLayers = new UIToggle(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_CUBE_LAYERS, false, (b) ->
        {
            if (this.outline != null)
            {
                this.outline.cubeLayers.set(b.getValue());
            }
        });
        this.cubeFillers = new UIToggle(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_CUBE_FILLERS, false, (b) ->
        {
            if (this.outline != null)
            {
                this.outline.cubeFillers.set(b.getValue());
            }
        });

        /* Three ways to color the outline as one choice, like the Geometry outline: the gradient is the stored mode, the rainbow stays the keyed switch */
        this.mode = new UIModifierChoiceStrip((b) -> this.writeMode(b.getValue()));

        for (int i = 0; i < MODES.length; i++)
        {
            this.mode.option(MODE_ICONS[i], UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_MODE_VALUE.get(MODES[i]));
        }

        this.rainbowSpeed = this.keyedFloat(OutlineModifier.class, "rainbow_speed", (m, v) -> m.rainbowSpeed.set(v));
        this.rainbowSpeed.limit(0D, OutlineStyle.MAX_SPEED);

        this.rainbowScale = this.keyedFloat(OutlineModifier.class, "rainbow_scale", (m, v) -> m.rainbowScale.set(v));
        this.rainbowScale.limit(OutlineStyle.MIN_SCALE, OutlineStyle.MAX_SCALE);

        this.gradientScale = this.keyedFloat(OutlineModifier.class, OutlineModifier.GRADIENT_SCALE, (m, v) -> m.gradientScale.set(v));
        /* No upper bound on the control (it would be a slider): the style takes the scale to its range */
        this.gradientScale.limit(OutlineGradient.MIN_CYCLES);

        this.gradientAngle = this.keyedFloat(OutlineModifier.class, OutlineModifier.GRADIENT_ANGLE, (m, v) -> m.gradientAngle.set(v));
        this.gradientOffset = this.keyedFloat(OutlineModifier.class, OutlineModifier.GRADIENT_OFFSET, (m, v) -> m.gradientOffset.set(v));
        this.gradientColors = new UIOutlineGradientColors(new UIOutlineGradientColors.Host()
        {
            @Override
            public UITrackpad trackpad(String param, Consumer<Float> stored)
            {
                return UIOutlineModifierPanel.this.keyedFloat(OutlineModifier.class, param, (m, v) -> stored.accept(v));
            }

            @Override
            public float read(String param, float stored)
            {
                return UIOutlineModifierPanel.this.read(param, stored);
            }

            @Override
            public ModifierAnimatableSink sink()
            {
                return UIOutlineModifierPanel.this.animatableSink;
            }

            @Override
            public void relayout()
            {
                UIOutlineModifierPanel.this.relayoutInspectorKeepingScroll();
            }

            @Override
            public void writeChannels(String prefix, int argb)
            {
                UIOutlineModifierPanel.this.writeChannels(prefix, argb);
            }
        });

        /* Keyed like the rainbow: held between keys */
        this.deterministic = new UIToggle(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_DETERMINISTIC, true, (b) ->
        {
            if (this.outline == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeBoolean("deterministic", b.getValue());
            }
            else
            {
                this.outline.deterministic.set(b.getValue());
            }
        });

        /* A tip on every option */
        this.color.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_TIP.get("color"));
        this.thickness.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_TIP.get("thickness"));
        this.mode.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_TIP.get("mode"));
        this.cubeLayers.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_TIP.get("cube_layers"));
        this.cubeFillers.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_TIP.get("cube_fillers"));
        this.gradientScale.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_TIP.get("gradient_scale"));
        this.gradientAngle.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_TIP.get("gradient_angle"));
        this.gradientOffset.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_TIP.get("gradient_offset"));
        this.rainbowSpeed.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_TIP.get("rainbow_speed"));
        this.rainbowScale.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_TIP.get("rainbow_scale"));
        this.deterministic.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_TIP.get("deterministic"));

        /* What the keyed controls that are not trackpads write, for the key markers of the sections */
        this.keyedParams(this.color, "color_r", "color_g", "color_b", "color_a");
        this.keyedParams(this.perCube.strip, OutlinePerCube.PARAM);
        this.keyedParams(this.mode, "rainbow");
        this.keyedParams(this.deterministic, "deterministic");

        this.mountLayout();
    }

    @Override
    protected void addTypeControls()
    {
        this.colorRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_COLOR, this.color);
        this.rainbowRows = new UIElement[] {
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_RAINBOW_SPEED, this.rainbowSpeed),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_RAINBOW_SCALE, this.rainbowScale),
            this.deterministic
        };
        this.styleRows = new UIElement[] {
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_MODE, this.mode),
            this.perCube.stripRow,
            this.perCube.opacityRow,
            this.cubeLayers,
            this.cubeFillers,
            this.colorRow,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_THICKNESS, this.thickness),
            this.rainbowRows[0],
            this.rainbowRows[1],
            this.rainbowRows[2]
        };
        this.styleSection = UIModifierSections.section("outline.style", UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_SECTION, true, this.styleRows);
        this.addTypeControl(this.styleSection);
        this.gradientSection = UIModifierSections.section(
            "outline.gradient", UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_SECTION, false,
            this.gradientColors.element(),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GRADIENT_ROW.get("scale"), this.gradientScale),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GRADIENT_ROW.get("angle"), this.gradientAngle),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GRADIENT_ROW.get("offset"), this.gradientOffset)
        );
        this.addTypeControl(this.gradientSection);
    }

    @Override
    protected boolean showsTypeControl(UIElement element)
    {
        return element != this.gradientSection || this.gradientShown;
    }

    /**
     * Leaves out what the mode does not use: the gradient (stored) takes the place of the color and of the rainbow; the
     * rainbow rows are dimmed where the keyed rainbow switch is off in a film, and left out in the form editor, as the opacity
     * of the inner lines is where the outline goes only around the form or around every cube, and what has lines of its own
     * where it goes only around the form.
     */
    private void refreshModeRows()
    {
        if (this.outline == null || this.styleSection == null)
        {
            return;
        }

        int index = this.modeIndex();
        boolean gradient = index == 2;
        boolean keyed = this.animatableSink != null;
        List<UIElement> rainbow = List.of(this.rainbowRows);

        boolean changed = this.modeRows.layout(this.styleSection, this.styleRows, (row) ->
        {
            if (!this.perCube.shows(row) || (row == this.cubeLayers || row == this.cubeFillers) && !keyed && !this.perCube.hasLines())
            {
                return false;
            }

            if (gradient)
            {
                return row != this.colorRow && !rainbow.contains(row);
            }

            return index == 1 || keyed || !rainbow.contains(row);
        });
        this.modeRows.dim(!gradient && index != 1, this.rainbowRows);
        this.perCube.dim(this.modeRows);
        this.modeRows.dim(!this.perCube.hasLines(), this.cubeLayers, this.cubeFillers);

        if (gradient != this.gradientShown)
        {
            this.gradientShown = gradient;
            this.remountTypeControls();
        }
        else if (changed)
        {
            this.relayoutInspectorKeepingScroll();
        }
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.outline = modifier instanceof OutlineModifier ? (OutlineModifier) modifier : null;

        this.perCube.bind(this.outline == null ? null : this.outline.perCube);

        if (this.outline != null)
        {
            this.gradientColors.bind(this.outline, this.outline.gradientStops);
        }

        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.outline == null)
        {
            return;
        }

        this.suppressColorSync = true;

        try
        {
            this.color.setColor(this.readColor());
        }
        finally
        {
            this.suppressColorSync = false;
        }

        this.thickness.setValue(this.read("thickness", this.outline.thickness.get()));
        this.suppressModeSync = true;

        try
        {
            this.mode.setValue(this.modeIndex());
        }
        finally
        {
            this.suppressModeSync = false;
        }

        this.perCube.fill();
        this.cubeLayers.setValue(this.outline.cubeLayers.get());
        this.cubeFillers.setValue(this.outline.cubeFillers.get());
        this.refreshModeRows();

        this.gradientScale.setValue(this.read(OutlineModifier.GRADIENT_SCALE, this.outline.gradientScale.get()));
        this.gradientAngle.setValue(this.read(OutlineModifier.GRADIENT_ANGLE, this.outline.gradientAngle.get()));
        this.gradientOffset.setValue(this.read(OutlineModifier.GRADIENT_OFFSET, this.outline.gradientOffset.get()));
        this.gradientColors.fillFields();
        this.rainbowSpeed.setValue(this.read("rainbow_speed", this.outline.rainbowSpeed.get()));
        this.rainbowScale.setValue(this.read("rainbow_scale", this.outline.rainbowScale.get()));
        this.deterministic.setValue(this.animatableSink != null ? this.animatableSink.readBoolean("deterministic", this.outline.deterministic.get()) : this.outline.deterministic.get());
    }

    /** The choice the selector shows: the gradient when that is the mode, else the rainbow when its switch is on at the playhead, else the plain color. */
    private int modeIndex()
    {
        if (this.outline.getColorMode() == OutlineColorMode.GRADIENT)
        {
            return 2;
        }

        boolean rainbow = this.animatableSink != null ? this.animatableSink.readBoolean("rainbow", this.outline.rainbow.get()) : this.outline.rainbow.get();

        return rainbow ? 1 : 0;
    }

    /** The mode is stored; the rainbow is the keyed switch, so choosing it in a film keys it at the playhead, as the switch always did. */
    private void writeMode(int index)
    {
        if (this.outline == null || this.suppressModeSync)
        {
            return;
        }

        this.outline.colorMode.set((index == 2 ? OutlineColorMode.GRADIENT : OutlineColorMode.SOLID).id);

        if (index != 2)
        {
            if (this.animatableSink != null)
            {
                this.animatableSink.writeBoolean("rainbow", index == 1);
            }
            else
            {
                this.outline.rainbow.set(index == 1);
            }
        }

        this.refreshModeRows();
    }

    /** Writes the four channels of a packed color through the sink, to the params that begin with {@code prefix}. */
    private void writeChannels(String prefix, int argb)
    {
        this.oneStep(() ->
        {
            this.animatableSink.writeFloat(prefix + "r", (argb >> 16 & 255) / 255F);
            this.animatableSink.writeFloat(prefix + "g", (argb >> 8 & 255) / 255F);
            this.animatableSink.writeFloat(prefix + "b", (argb & 255) / 255F);
            this.animatableSink.writeFloat(prefix + "a", (argb >>> 24 & 255) / 255F);
        });
    }

    private float read(String param, float stored)
    {
        return this.animatableSink != null ? this.animatableSink.readFloat(param, stored) : stored;
    }

    private int readColor()
    {
        float r = this.read("color_r", this.outline.colorR.get());
        float g = this.read("color_g", this.outline.colorG.get());
        float b = this.read("color_b", this.outline.colorB.get());
        float a = this.read("color_a", this.outline.colorA.get());

        return channel(a) << 24 | channel(r) << 16 | channel(g) << 8 | channel(b);
    }

    private static int channel(float value)
    {
        return Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
    }

    private void writeColor(int argb)
    {
        if (this.suppressColorSync || this.outline == null)
        {
            return;
        }

        float a = (argb >>> 24 & 255) / 255F;
        float r = (argb >> 16 & 255) / 255F;
        float g = (argb >> 8 & 255) / 255F;
        float b = (argb & 255) / 255F;

        if (this.animatableSink != null)
        {
            this.oneStep(() ->
            {
                this.animatableSink.writeFloat("color_r", r);
                this.animatableSink.writeFloat("color_g", g);
                this.animatableSink.writeFloat("color_b", b);
                this.animatableSink.writeFloat("color_a", a);
            });
        }
        else
        {
            this.outline.setColor(argb);
        }
    }
}
