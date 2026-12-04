package mchorse.bbs_mod.modifiers.glint;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.modifiers.effects.GlintTarget;
import mchorse.bbs_mod.modifiers.effects.IGlintModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;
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
        return pack(this.colorR.get(), this.colorG.get(), this.colorB.get(), this.colorA.get());
    }

    public void setColor(int argb)
    {
        this.colorA.set((argb >>> 24 & 255) / 255F);
        this.colorR.set((argb >> 16 & 255) / 255F);
        this.colorG.set((argb >> 8 & 255) / 255F);
        this.colorB.set((argb & 255) / 255F);
    }

    private static int pack(float r, float g, float b, float a)
    {
        return channel(a) << 24 | channel(r) << 16 | channel(g) << 8 | channel(b);
    }

    private static int channel(float value)
    {
        return Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
    }

    /** The style at a tick: the keyed values (with the Variables rules in force on the host), the stored value for the rest. */
    public GlintStyle style(ModifierKeyframeContext keyContext, ModifierKeyframeMaps maps, float tick)
    {
        String id = this.instanceId.get();
        int color = pack(
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "color_r", tick, this.colorR.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "color_g", tick, this.colorG.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "color_b", tick, this.colorB.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "color_a", tick, this.colorA.get())
        );

        return GlintStyle.of(
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "intensity", tick, this.intensity.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "speed", tick, this.speed.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "scale", tick, this.scale.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "angle", tick, this.angle.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "phase", tick, this.phase.get()),
            color,
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "hue", tick, this.hue.get()),
            ModifierParamResolver.resolveBooleanHost(keyContext, maps, id, "rainbow", tick, this.rainbow.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "rainbow_speed", tick, this.rainbowSpeed.get()),
            ModifierParamResolver.resolveBooleanHost(keyContext, maps, id, "deterministic", tick, this.deterministic.get()),
            tick,
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "darkness", tick, this.darkness.get()),
            GlintBlend.fromId(this.blend.get()),
            GlintMapping.fromId(this.mapping.get()),
            ModifierParamResolver.resolveLink(keyContext, maps, id, TEXTURE, tick, this.texture.get())
        );
    }

    @Override
    public void contributeGlint(GlintTarget target, ModifierEnv env)
    {
        boolean enabled = !this.isMuted() && ModifierParamResolver.resolveBooleanHost(
            env.keyContext(), env.maps(), this.instanceId.get(), "enabled", env.tick(), this.enabled.get()
        );

        if (!enabled)
        {
            return;
        }

        GlintStyle style = this.style(env.keyContext(), env.maps(), env.tick());

        /* A host with no keys (the form editor) reads the scope that is stored */
        if (env.maps() == null || env.keyContext() == ModifierKeyframeContext.FORM_DEFAULTS)
        {
            this.contribute(target, style, LimbReach.of(this, env, target.prefix()));

            return;
        }

        /* The scope is animatable, as in the Shake: the form and the limbs each have a weight (the stored scope when nothing is
         * keyed), and a glint with both weights reaches the form and its limbs, each in proportion */
        float epsilon = ModifierScopeWeights.applyEpsilon();
        float form = ModifierScopeWeights.resolveForm(env.keyContext(), env.maps(), this.instanceId.get(), env.tick(), this.targetFilter);
        float limb = ModifierScopeWeights.resolveLimb(env.keyContext(), env.maps(), this.instanceId.get(), env.tick(), this.targetFilter);

        if (form > epsilon)
        {
            this.contribute(target, style.weighted(form), LimbReach.of(this, env, target.prefix(), ModifierScope.FORM));
        }

        if (limb > epsilon)
        {
            this.contribute(target, style.weighted(limb), LimbReach.of(this, env, target.prefix(), ModifierScope.LIMB));
        }
    }

    private void contribute(GlintTarget target, GlintStyle style, LimbReach reach)
    {
        if (!reach.isNone())
        {
            target.table().contribute(style, reach.limbs(), reach.whole(), this.geometryOnly.get(), this.renderLayers.reach());
        }
    }
}
