package mchorse.bbs_mod.modifiers.types.glint;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.glint.GlintBlend;
import mchorse.bbs_mod.modifiers.glint.GlintMapping;
import mchorse.bbs_mod.modifiers.glint.GlintModifier;
import mchorse.bbs_mod.modifiers.glint.GlintModifierType;
import mchorse.bbs_mod.modifiers.glint.GlintStyle;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierLimbTreeFiller;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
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
    public static final IKey PHASE = L10n.lang("bbs.ui.forms.editors.modifiers.var.shake.phase");
    public static final IKey DETERMINISTIC = L10n.lang("bbs.ui.camera.panels.deterministic");
    public static final IKey GEOMETRY_ONLY = L10n.lang("bbs.ui.forms.editors.modifiers.glint.geometry_only");
    public static final IKey DARKNESS = L10n.lang("bbs.ui.forms.editors.modifiers.glint.darkness_label");
    public static final IKey BLEND = L10n.lang("bbs.ui.forms.editors.modifiers.glint.blend_label");
    public static final IKey MAPPING = L10n.lang("bbs.ui.forms.editors.modifiers.glint.mapping_label");
    public static final IKey SHADER_NOTE = L10n.lang("bbs.ui.forms.editors.modifiers.glint.shader_note");
    public static final IKey MAPPING_NOTE = L10n.lang("bbs.ui.forms.editors.modifiers.glint.mapping_note");
    public static final IKey SELECT_GEOMETRY = L10n.lang("bbs.ui.forms.editors.modifiers.glint.select_geometry");
    public static final IKey SELECT_GEOMETRY_TOOLTIP = L10n.lang("bbs.ui.forms.editors.modifiers.glint.select_geometry.tooltip");
    public static final IKey GEOMETRY_ONLY_TOOLTIP = L10n.lang("bbs.ui.forms.editors.modifiers.glint.geometry_only.tooltip");

    public final UIColor color;
    public final UITrackpad intensity;
    public final UITrackpad speed;
    public final UITrackpad scale;
    public final UITrackpad angle;
    public final UITrackpad phase;
    public final UIToggle deterministic;
    public final UITrackpad darkness;
    public final UICirculate blend;
    public final UICirculate mapping;
    public final UIToggle geometryOnly;
    public final UIButton selectGeometry;
    public final UIButton pickTexture;

    private GlintModifier glint;
    private boolean suppressColorSync;

    public UIGlintModifierPanel()
    {
        this.color = new UIColor((c) -> this.writeColor(c)).withAlpha();
        this.color.direction(Direction.LEFT);

        this.intensity = this.floatTrackpad("intensity", (m, v) -> m.intensity.set(v));
        this.intensity.limit(0D, GlintStyle.MAX_INTENSITY);

        this.speed = this.floatTrackpad("speed", (m, v) -> m.speed.set(v));
        this.speed.limit(-GlintStyle.MAX_SPEED, GlintStyle.MAX_SPEED);

        this.scale = this.floatTrackpad("scale", (m, v) -> m.scale.set(v));
        this.scale.limit(GlintStyle.MIN_SCALE, GlintStyle.MAX_SCALE);

        this.angle = this.floatTrackpad("angle", (m, v) -> m.angle.set(v));
        this.angle.limit(-GlintStyle.MAX_ANGLE, GlintStyle.MAX_ANGLE);

        this.phase = this.floatTrackpad("phase", (m, v) -> m.phase.set(v));
        this.phase.limit(-GlintStyle.MAX_PHASE, GlintStyle.MAX_PHASE);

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
        this.blend.tooltip(SHADER_NOTE);

        this.mapping = new UICirculate((b) ->
        {
            if (this.glint != null)
            {
                this.glint.mapping.set(GlintMapping.values()[b.getValue()].id);
            }
        });
        this.mapping.addLabel(L10n.lang("bbs.ui.forms.editors.modifiers.glint.mapping.form"));
        this.mapping.addLabel(L10n.lang("bbs.ui.forms.editors.modifiers.glint.mapping.uv"));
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

        /* Not keyed: it only says which limbs the glint of the Form scope reaches */
        this.geometryOnly = new UIToggle(GEOMETRY_ONLY, true, (b) ->
        {
            if (this.glint != null)
            {
                this.glint.geometryOnly.set(b.getValue());
            }
        });
        this.geometryOnly.tooltip(GEOMETRY_ONLY_TOOLTIP);

        /* Below the bone tree of the Limb scope: checks the limbs that have geometry (a BOBJ model: weights) */
        this.selectGeometry = new UIButton(SELECT_GEOMETRY, (b) -> this.selectLimbs(this::hasGeometry));
        this.selectGeometry.tooltip(SELECT_GEOMETRY_TOOLTIP);
        this.setLimbFooter(this.selectGeometry);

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

        this.wireAnimatableTrackpad(trackpad);

        return trackpad;
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section(
            "glint.style", UIKeys.C_MODIFIER_TYPE.get(GlintModifierType.ID), true,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_COLOR, this.color),
            UI.labelRow(INTENSITY, this.intensity),
            UI.labelRow(SPEED, this.speed),
            UI.labelRow(SCALE, this.scale),
            UI.labelRow(ANGLE, this.angle),
            UI.labelRow(PHASE, this.phase),
            this.deterministic,
            this.geometryOnly
        ));
        this.addTypeControl(UIModifierSections.section(
            "glint.look", UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SHAPE_TEXTURE, false,
            this.pickTexture,
            UI.labelRow(MAPPING, this.mapping),
            UI.labelRow(DARKNESS, this.darkness),
            UI.labelRow(BLEND, this.blend)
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

    /** Whether a limb target of the tree draws something: cubes or meshes, or for a BOBJ model, weights on the mesh. */
    private boolean hasGeometry(String target)
    {
        ModelInstance instance = this.selectedLimbForm() == null ? null : ModifierLimbTreeFiller.modelOf(this.selectedLimbForm());

        if (instance == null)
        {
            return false;
        }

        String prefix = this.selectedLimbPrefix();
        String local = target.startsWith(prefix) ? target.substring(prefix.length()) : target;

        if (instance.model instanceof Model cubic)
        {
            for (ModelGroup group : cubic.getAllGroups())
            {
                if (local.equals(LimbTarget.boneId(group.id)))
                {
                    return !group.cubes.isEmpty() || !group.meshes.isEmpty();
                }
            }
        }
        else if (instance.model instanceof BOBJModel bobj)
        {
            for (BOBJBone bone : bobj.getAllBOBJBones())
            {
                if (local.equals(LimbTarget.boneId(bone.name)))
                {
                    return bobj.boneDeformsMesh(bone.index);
                }
            }
        }

        return false;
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
        this.darkness.setValue(this.read("darkness", this.glint.darkness.get()));
        this.blend.setValue(GlintBlend.fromId(this.glint.blend.get()).ordinal());
        this.mapping.setValue(GlintMapping.fromId(this.glint.mapping.get()).ordinal());
        this.deterministic.setValue(this.animatableSink != null ? this.animatableSink.readBoolean("deterministic", this.glint.deterministic.get()) : this.glint.deterministic.get());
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
