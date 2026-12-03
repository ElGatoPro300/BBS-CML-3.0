package mchorse.bbs_mod.modifiers.types.glint;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.glint.GlintBlend;
import mchorse.bbs_mod.modifiers.glint.GlintMapping;
import mchorse.bbs_mod.modifiers.glint.GlintModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierModeRows;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierChoiceStrip;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

import java.util.function.BiConsumer;

/**
 * Inspector for {@link GlintModifier}: the strength, speed, size, angle and colour of the glint and the clock it
 * follows. In a film or an animation state the values are keyed through the animatable sink; in the form editor they
 * are stored on the modifier.
 */
public class UIGlintModifierPanel extends UIModifierPanel
{
    public static final IKey INTENSITY = L10n.lang("bbs.ui.forms.editors.modifiers.var.color.intensity");
    public static final IKey SPEED = L10n.lang("bbs.ui.forms.editors.modifiers.var.shake.speed");
    public static final IKey SCALE = L10n.lang("bbs.ui.transforms.scale");
    public static final IKey ANGLE = L10n.lang("bbs.ui.camera.panels.angle");
    public static final IKey HUE = L10n.lang("bbs.ui.forms.editors.modifiers.var.color.hue");
    public static final IKey RAINBOW = L10n.lang("bbs.ui.forms.editors.modifiers.var.outline.rainbow");
    public static final IKey RAINBOW_SPEED = L10n.lang("bbs.ui.forms.editors.modifiers.var.outline.rainbow_speed");
    public static final IKey PHASE = L10n.lang("bbs.ui.forms.editors.modifiers.var.shake.phase");
    public static final IKey DETERMINISTIC = L10n.lang("bbs.ui.camera.panels.deterministic");
    public static final IKey GEOMETRY_ONLY = L10n.lang("bbs.ui.forms.editors.modifiers.glint.geometry_only");
    public static final IKey DARKNESS = L10n.lang("bbs.ui.forms.editors.modifiers.glint.darkness_label");
    public static final IKey BLEND = L10n.lang("bbs.ui.forms.editors.modifiers.glint.blend_label");
    public static final IKey MAPPING = L10n.lang("bbs.ui.forms.editors.modifiers.glint.mapping_label");
    public static final IKey SHADER_NOTE = L10n.lang("bbs.ui.forms.editors.modifiers.glint.shader_note");
    public static final IKey MAPPING_NOTE = L10n.lang("bbs.ui.forms.editors.modifiers.glint.mapping_note");
    public static final IKey GEOMETRY_ONLY_TOOLTIP = L10n.lang("bbs.ui.forms.editors.modifiers.glint.geometry_only.tooltip");

    public final UIColor color;
    public final UITrackpad intensity;
    public final UITrackpad speed;
    public final UITrackpad scale;
    public final UITrackpad angle;
    public final UITrackpad phase;
    public final UITrackpad hue;
    public final UIToggle rainbow;
    public final UITrackpad rainbowSpeed;
    public final UIToggle deterministic;
    public final UITrackpad darkness;
    public final UICirculate blend;
    public final UIModifierChoiceStrip mapping;
    public final UIToggle geometryOnly;
    public final UIButton pickTexture;
    private final UIElement textureRow = new UIElement().h(20);

    private final ModifierModeRows modeRows = new ModifierModeRows();
    private UISection styleSection;
    private UIElement[] styleRows;
    private UIElement rainbowSpeedRow;

    private GlintModifier glint;
    private boolean suppressColorSync;

    public UIGlintModifierPanel()
    {
        this.color = new UIColor((c) -> this.writeColor(c)).withAlpha();
        this.color.direction(Direction.LEFT);

        this.intensity = this.floatTrackpad("intensity", (m, v) -> m.intensity.set(v));
        this.intensity.limit(0D);

        this.speed = this.floatTrackpad("speed", (m, v) -> m.speed.set(v));

        this.scale = this.floatTrackpad("scale", (m, v) -> m.scale.set(v));

        this.angle = this.floatTrackpad("angle", (m, v) -> m.angle.set(v));

        this.phase = this.floatTrackpad("phase", (m, v) -> m.phase.set(v));

        this.hue = this.floatTrackpad("hue", (m, v) -> m.hue.set(v));

        this.rainbow = new UIToggle(RAINBOW, false, (b) ->
        {
            if (this.glint == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeBoolean("rainbow", b.getValue());
            }
            else
            {
                this.glint.rainbow.set(b.getValue());
            }

            this.refreshModeRows();
        });

        this.rainbowSpeed = this.floatTrackpad("rainbow_speed", (m, v) -> m.rainbowSpeed.set(v));

        this.darkness = this.floatTrackpad("darkness", (m, v) -> m.darkness.set(v));
        this.darkness.limit(0D, 1D);
        this.darkness.tooltip(SHADER_NOTE);

        /* Not keyed: they are stored on the modifier in a film too */
        this.blend = new UICirculate((b) ->
        {
            if (this.glint != null)
            {
                this.glint.blend.set(GlintBlend.values()[b.getValue()].id);
            }
        });
        this.blend.addLabel(L10n.lang("bbs.ui.forms.editors.modifiers.glint.blend.vanilla"));
        this.blend.addLabel(L10n.lang("bbs.ui.forms.editors.modifiers.glint.blend.additive"));
        this.blend.addLabel(L10n.lang("bbs.ui.forms.editors.modifiers.glint.blend.screen"));
        this.blend.addLabel(L10n.lang("bbs.ui.forms.editors.modifiers.glint.blend.alpha"));
        this.blend.addLabel(L10n.lang("bbs.ui.forms.editors.modifiers.glint.blend.multiply"));
        this.blend.addLabel(L10n.lang("bbs.ui.forms.editors.modifiers.glint.blend.subtract"));
        this.blend.addLabel(L10n.lang("bbs.ui.forms.editors.modifiers.glint.blend.maximum"));
        this.blend.addLabel(L10n.lang("bbs.ui.forms.editors.modifiers.glint.blend.minimum"));
        this.blend.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("glint.blend"));

        this.mapping = new UIModifierChoiceStrip((b) ->
        {
            if (this.glint != null)
            {
                this.glint.mapping.set(GlintMapping.values()[b.getValue()].id);
            }
        });
        this.mapping.option(Icons.MORPH, L10n.lang("bbs.ui.forms.editors.modifiers.glint.mapping.form"));
        this.mapping.option(Icons.IMAGE, L10n.lang("bbs.ui.forms.editors.modifiers.glint.mapping.uv"));
        this.mapping.tooltip(MAPPING_NOTE);

        this.deterministic = new UIToggle(DETERMINISTIC, false, (b) ->
        {
            if (this.glint == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeBoolean("deterministic", b.getValue());
            }
            else
            {
                this.glint.deterministic.set(b.getValue());
            }
        });

        this.pickTexture = new UIButton(UIKeys.FORMS_EDITORS_BILLBOARD_PICK_TEXTURE, (b) ->
        {
            if (this.glint == null)
            {
                return;
            }

            Link current = this.animatableSink != null ? this.animatableSink.readLink(GlintModifier.TEXTURE, this.glint.texture.get()) : this.glint.texture.get();

            UITexturePicker.open(b.getContext(), current, (link) ->
            {
                /* In a film or a state the image is keyed at the playhead; in the form editor it is the stored one */
                if (this.animatableSink != null)
                {
                    this.animatableSink.writeLink(GlintModifier.TEXTURE, link);
                }
                else
                {
                    this.glint.texture.set(link);
                }
            });
        });

        /* The image goes back to the one of vanilla: the stored image is cleared, a keyed one gets a key with no image */
        UIIcon clearTexture = new UIIcon(Icons.CLOSE, (b) ->
        {
            if (this.glint == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.clearLink(GlintModifier.TEXTURE);
            }
            else
            {
                this.glint.texture.set(null);
            }
        });

        clearTexture.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_CLEAR_TEXTURE);
        this.pickTexture.relative(this.textureRow).xy(0, 0).w(1F, -22).h(20);
        clearTexture.relative(this.textureRow).x(1F, -20).y(0).wh(20, 20);
        this.textureRow.add(this.pickTexture, clearTexture);

        /* Not keyed: it only says which limbs the glint of the Form scope reaches */
        this.geometryOnly = new UIToggle(GEOMETRY_ONLY, true, (b) ->
        {
            if (this.glint != null)
            {
                this.glint.geometryOnly.set(b.getValue());
            }
        });
        this.geometryOnly.tooltip(GEOMETRY_ONLY_TOOLTIP);

        /* A tip on every option */
        this.color.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("glint.color"));
        this.hue.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("glint.hue"));
        this.rainbow.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("glint.rainbow"));
        this.rainbowSpeed.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("glint.rainbow_speed"));
        this.intensity.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("glint.intensity"));
        this.speed.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("glint.speed"));
        this.scale.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("glint.scale"));
        this.angle.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("glint.angle"));
        this.phase.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("glint.phase"));
        this.deterministic.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("glint.deterministic"));
        this.pickTexture.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("glint.texture"));

        /* What the keyed controls that are not trackpads write, for the key markers of the sections */
        this.keyedParams(this.color, "color_r", "color_g", "color_b", "color_a");
        this.keyedParams(this.rainbow, "rainbow");
        this.keyedParams(this.deterministic, "deterministic");
        this.keyedParams(this.pickTexture, GlintModifier.TEXTURE);

        this.mountLayout();
    }

    private UITrackpad floatTrackpad(String param, BiConsumer<GlintModifier, Float> write)
    {
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            if (this.glint == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeFloat(param, v.floatValue());
            }
            else
            {
                write.accept(this.glint, v.floatValue());
            }
        });

        this.wireAnimatableTrackpad(trackpad, param);

        return trackpad;
    }

    @Override
    protected void addTypeControls()
    {
        this.rainbowSpeedRow = UI.labelRow(RAINBOW_SPEED, this.rainbowSpeed);
        /* Three short groups, as the particle editor has: the colour, the motion of the stripes, and how they are laid on the form */
        this.styleRows = new UIElement[] {
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_COLOR, this.color),
            UI.labelRow(HUE, this.hue),
            this.rainbow,
            this.rainbowSpeedRow,
            UI.labelRow(INTENSITY, this.intensity)
        };
        this.styleSection = UIModifierSections.section("glint.color", UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_COLOR, true, this.styleRows);
        this.addTypeControl(this.styleSection);
        this.addTypeControl(UIModifierSections.section(
            "glint.motion", UIKeys.FORMS_EDITORS_MODIFIERS_SHAKE_SECTION_MOTION, true,
            UI.labelRow(SPEED, this.speed),
            UI.labelRow(SCALE, this.scale),
            UI.labelRow(ANGLE, this.angle),
            UI.labelRow(PHASE, this.phase),
            this.deterministic
        ));
        this.addTypeControl(UIModifierSections.section(
            "glint.look", UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SHAPE_TEXTURE, false,
            this.textureRow,
            UI.labelRow(MAPPING, this.mapping),
            UI.labelRow(DARKNESS, this.darkness),
            UI.labelRow(BLEND, this.blend),
            this.geometryOnly
        ));
    }

    /** The toggle of the Form scope means nothing in the Limb scope, where the button below the tree does the job. */
    @Override
    protected void onLimbTreeMounted()
    {
        this.geometryOnly.setVisible(false);
    }

    @Override
    protected void onLimbTreeRemoved()
    {
        this.geometryOnly.setVisible(true);
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.glint = modifier instanceof GlintModifier ? (GlintModifier) modifier : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.glint == null)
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

        this.intensity.setValue(this.read("intensity", this.glint.intensity.get()));
        this.speed.setValue(this.read("speed", this.glint.speed.get()));
        this.scale.setValue(this.read("scale", this.glint.scale.get()));
        this.angle.setValue(this.read("angle", this.glint.angle.get()));
        this.phase.setValue(this.read("phase", this.glint.phase.get()));
        this.geometryOnly.setValue(this.glint.geometryOnly.get());
        this.hue.setValue(this.read("hue", this.glint.hue.get()));
        this.rainbow.setValue(this.animatableSink != null ? this.animatableSink.readBoolean("rainbow", this.glint.rainbow.get()) : this.glint.rainbow.get());
        this.rainbowSpeed.setValue(this.read("rainbow_speed", this.glint.rainbowSpeed.get()));
        this.refreshModeRows();
        this.darkness.setValue(this.read("darkness", this.glint.darkness.get()));
        this.blend.setValue(GlintBlend.fromId(this.glint.blend.get()).ordinal());
        this.mapping.setValue(GlintMapping.fromId(this.glint.mapping.get()).ordinal());
        this.deterministic.setValue(this.animatableSink != null ? this.animatableSink.readBoolean("deterministic", this.glint.deterministic.get()) : this.glint.deterministic.get());
    }

    /** The rainbow speed only matters with the rainbow on: dimmed where the keyed switch is off in a film, left out in the form editor. */
    private void refreshModeRows()
    {
        if (this.glint == null || this.styleSection == null)
        {
            return;
        }

        boolean on = this.rainbow.getValue();
        boolean keyed = this.animatableSink != null;

        if (this.modeRows.layout(this.styleSection, this.styleRows, (row) -> row != this.rainbowSpeedRow || on || keyed))
        {
            this.relayoutInspectorKeepingScroll();
        }

        this.modeRows.dim(!on, this.rainbowSpeedRow);
    }

    private float read(String param, float stored)
    {
        return this.animatableSink != null ? this.animatableSink.readFloat(param, stored) : stored;
    }

    private int readColor()
    {
        float r = this.read("color_r", this.glint.colorR.get());
        float g = this.read("color_g", this.glint.colorG.get());
        float b = this.read("color_b", this.glint.colorB.get());
        float a = this.read("color_a", this.glint.colorA.get());

        return channel(a) << 24 | channel(r) << 16 | channel(g) << 8 | channel(b);
    }

    private static int channel(float value)
    {
        return Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
    }

    private void writeColor(int argb)
    {
        if (this.suppressColorSync || this.glint == null)
        {
            return;
        }

        float a = (argb >>> 24 & 255) / 255F;
        float r = (argb >> 16 & 255) / 255F;
        float g = (argb >> 8 & 255) / 255F;
        float b = (argb & 255) / 255F;

        if (this.animatableSink != null)
        {
            this.animatableSink.writeFloat("color_r", r);
            this.animatableSink.writeFloat("color_g", g);
            this.animatableSink.writeFloat("color_b", b);
            this.animatableSink.writeFloat("color_a", a);
        }
        else
        {
            this.glint.setColor(argb);
        }
    }
}
