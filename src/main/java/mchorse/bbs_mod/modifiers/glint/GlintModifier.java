package mchorse.bbs_mod.modifiers.glint;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.modifiers.effects.GlintTarget;
import mchorse.bbs_mod.modifiers.effects.IGlintModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierColor;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;
import mchorse.bbs_mod.modifiers.runtime.ModifierScopeSplit;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/**
 * The enchantment glint drawn over a form or over some of its limbs: the same pass vanilla draws over an enchanted item,
 * with its speed, size, angle, color and strength as parameters. Every parameter has the vanilla value by default.
 *
 * <p>The color is four float channels (0 to 1), as in the Outline. The stack composes several of them by stacking
 * layers in {@link GlintTable}; drawing is the renderer's business.</p>
 */
public class GlintModifier extends Modifier implements IGlintModifier
{
    /** The id of the keyed image. */
    public static final String TEXTURE = "texture";

    public final ValueFloat intensity = new ValueFloat("intensity", GlintStyle.DEFAULT_INTENSITY, 0F, GlintStyle.MAX_INTENSITY);
    public final ValueFloat speed = new ValueFloat("speed", GlintStyle.DEFAULT_SPEED, -GlintStyle.MAX_SPEED, GlintStyle.MAX_SPEED);
    public final ValueFloat scale = new ValueFloat("scale", GlintStyle.DEFAULT_SCALE, GlintStyle.MIN_SCALE, GlintStyle.MAX_SCALE);
    public final ValueFloat angle = new ValueFloat("angle", GlintStyle.DEFAULT_ANGLE, -GlintStyle.MAX_ANGLE, GlintStyle.MAX_ANGLE);
    public final ValueFloat phase = new ValueFloat("phase", 0F, -GlintStyle.MAX_PHASE, GlintStyle.MAX_PHASE);
    public final ValueFloat colorR = new ValueFloat("color_r", 1F, 0F, 1F);
    public final ValueFloat colorG = new ValueFloat("color_g", 1F, 0F, 1F);
    public final ValueFloat colorB = new ValueFloat("color_b", 1F, 0F, 1F);
    public final ValueFloat colorA = new ValueFloat("color_a", 1F, 0F, 1F);
    /** Turns the hue of the color, in degrees; animated from 0 to 360 it goes through the whole spectrum. */
    public final ValueFloat hue = new ValueFloat("hue", 0F, -GlintStyle.MAX_HUE, GlintStyle.MAX_HUE);
    /** The tint goes through every hue by itself (held between keys). */
    public final ValueBoolean rainbow = new ValueBoolean("rainbow", false);
    public final ValueFloat rainbowSpeed = new ValueFloat("rainbow_speed", GlintStyle.DEFAULT_RAINBOW_SPEED, -GlintStyle.MAX_SPEED, GlintStyle.MAX_SPEED);
    /** Follow the tick of the modifier instead of the wall clock. Animatable (held between keys). */
    public final ValueBoolean deterministic = new ValueBoolean("deterministic", false);
    public final ValueFloat darkness = new ValueFloat("darkness", GlintStyle.DEFAULT_DARKNESS, 0F, 1F);
    /** Not keyed. */
    public final ValueString blend = new ValueString("blend", GlintBlend.VANILLA.id);
    /** Not keyed. The space the glint texture is read in: the whole form or the UV of the model. */
    public final ValueString mapping = new ValueString("mapping", GlintMapping.FORM.id);
    /** The glint image, keyed like the texture tracks of the forms; {@code null} is the one of vanilla. */
    public final ValueLink texture = new ValueLink(TEXTURE, null);
    /** Not keyed. Form scope: leave out the limbs without geometry, so armor and held items do not get a second glint. */
    public final ValueBoolean geometryOnly = new ValueBoolean("geometry_only", true);

    public GlintModifier()
    {
        this.add(this.intensity);
        this.add(this.speed);
        this.add(this.scale);
        this.add(this.angle);
        this.add(this.phase);
        this.add(this.colorR);
        this.add(this.colorG);
        this.add(this.colorB);
        this.add(this.colorA);
        this.add(this.hue);
        this.add(this.rainbow);
        this.add(this.rainbowSpeed);
        this.add(this.deterministic);
        this.add(this.darkness);
        this.add(this.blend);
        this.add(this.mapping);
        this.add(this.texture);
        this.add(this.geometryOnly);
    }

    @Override
    public Link getType()
    {
        return GlintModifierType.ID;
    }

    /** A label is flat: the UV of its text is the mapping that follows it everywhere (the form space of a model block stretches the pattern). */
    @Override
    public void configureForForm(Form form)
    {
        if (form instanceof LabelForm)
        {
            this.mapping.set(GlintMapping.UV.id);
        }
    }

    /** The stored color, packed ARGB. */
    public int getColor()
    {
        return ModifierColor.pack(this.colorR, this.colorG, this.colorB, this.colorA);
    }

    public void setColor(int argb)
    {
        ModifierColor.set(argb, this.colorR, this.colorG, this.colorB, this.colorA);
    }

    /** The style at a tick: the keyed values (with the Variables rules in force on the host), the stored value for the rest. */
    public GlintStyle style(ModifierKeyframeContext keyContext, ModifierKeyframeMaps maps, float tick)
    {
        String id = this.instanceId.get();
        int color = this.keyedColor(keyContext, maps, "color_", tick, this.colorR, this.colorG, this.colorB, this.colorA);

        return GlintStyle.of(
            this.keyedFloat(keyContext, maps, "intensity", tick, this.intensity.get()),
            this.keyedFloat(keyContext, maps, "speed", tick, this.speed.get()),
            this.keyedFloat(keyContext, maps, "scale", tick, this.scale.get()),
            this.keyedFloat(keyContext, maps, "angle", tick, this.angle.get()),
            this.keyedFloat(keyContext, maps, "phase", tick, this.phase.get()),
            color,
            this.keyedFloat(keyContext, maps, "hue", tick, this.hue.get()),
            this.keyedFlag(keyContext, maps, "rainbow", tick, this.rainbow.get()),
            this.keyedFloat(keyContext, maps, "rainbow_speed", tick, this.rainbowSpeed.get()),
            this.keyedFlag(keyContext, maps, "deterministic", tick, this.deterministic.get()),
            tick,
            this.keyedFloat(keyContext, maps, "darkness", tick, this.darkness.get()),
            GlintBlend.fromId(this.blend.get()),
            GlintMapping.fromId(this.mapping.get()),
            ModifierParamResolver.resolveLink(keyContext, maps, id, TEXTURE, tick, this.texture.get())
        );
    }

    @Override
    public void contributeGlint(GlintTarget target, ModifierEnv env)
    {
        boolean enabled = !this.isMuted() && this.keyedFlag(env, "enabled", this.enabled.get());

        if (!enabled)
        {
            return;
        }

        GlintStyle style = this.style(env.keyContext(), env.maps(), env.tick());

        ModifierScopeSplit.forEach(this, env, target.prefix(), (reach, weight) ->
            this.contribute(target, Float.isNaN(weight) ? style : style.weighted(weight), reach));
    }

    private void contribute(GlintTarget target, GlintStyle style, LimbReach reach)
    {
        if (!reach.isNone())
        {
            target.table().contribute(style, reach.limbs(), reach.whole(), this.geometryOnly.get(), this.renderLayers.reach());
        }
    }
}
