package mchorse.bbs_mod.modifiers.particleeffects;

import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.modifiers.effects.IParticleEffectsModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.ParticleEffectsTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/**
 * Gives vanilla particles off around a form, as the game does around a mob: now and then (continuous) or once (burst), from
 * a random place of the hitbox of the form or of an own area. The particles are not the ones of the world; the film makes,
 * moves and draws them apart from it.
 */
public class ParticleEffectsModifier extends Modifier implements IParticleEffectsModifier
{
    public static final Link ID = Link.bbs("particle_effects");
    /** The particles belong to layer 1 by default, so what is made for the holder (a colour) does not reach them. */
    public static final RenderLayerSet DEFAULT_LAYERS = RenderLayerSet.of(1);
    public static final float MAX_COUNT = 512F;
    public static final float MAX_FREQUENCY = 200F;
    public static final float MAX_SIZE = 64F;

    /** Keyed: 0 gives particles off now and then, 1 gives them once when the count goes above 0. */
    public final ValueFloat mode = new ValueFloat("mode", 0F, 0F, 1F);
    public final ValueString particle = new ValueString("particle", "minecraft:flame");
    public final ValueString arguments = new ValueString("arguments", "");
    public final ValueFloat count = new ValueFloat("count", 1F, 0F, MAX_COUNT);
    public final ValueFloat frequency = new ValueFloat("frequency", 4F, 1F, MAX_FREQUENCY);
    public final ValueFloat chance = new ValueFloat("chance", 1F, 0F, 1F);
    /** Keyed: 0 the hitbox of the form, 1 the own area. */
    public final ValueFloat areaMode = new ValueFloat("area_mode", 0F, 0F, 1F);
    public final ValueFloat shape = new ValueFloat("shape", (float) VanillaParticleForm.SHAPE_BOX, (float) VanillaParticleForm.SHAPE_POINT, (float) VanillaParticleForm.SHAPE_CONE);
    public final ValueFloat radius = new ValueFloat("radius", 0.5F, 0F, MAX_SIZE);
    public final ValueFloat areaX = new ValueFloat("area_x", 0.5F, 0F, MAX_SIZE);
    public final ValueFloat areaY = new ValueFloat("area_y", 0.5F, 0F, MAX_SIZE);
    public final ValueFloat areaZ = new ValueFloat("area_z", 0.5F, 0F, MAX_SIZE);
    public final ValueFloat offsetX = new ValueFloat("offset_x", 0F);
    public final ValueFloat offsetY = new ValueFloat("offset_y", 0F);
    public final ValueFloat offsetZ = new ValueFloat("offset_z", 0F);
    public final ValueFloat velocityX = new ValueFloat("velocity_x", 0F);
    public final ValueFloat velocityY = new ValueFloat("velocity_y", 0F);
    public final ValueFloat velocityZ = new ValueFloat("velocity_z", 0F);
    public final ValueFloat scatter = new ValueFloat("scatter", 0F, 0F, 4F);
    /** The particles start their random from it: another one, another look. */
    public final ValueFloat seed = new ValueFloat("seed", 0F, 0F, 1000000F);

    /** Whether a particle keeps the colour effects it was born with, as the particles of the game keep their colour. Not animatable. */
    public final ValueBoolean freezeAtBirth = new ValueBoolean("freeze_at_birth", true);

    /** Whether the colour of a particle is also set by the part of its life it has lived. Not animatable. */
    public final ValueBoolean ageGradient = new ValueBoolean("age_gradient", false);
    /** The stops of that gradient, as {@link AgeGradient#format} writes them. */
    public final ValueString ageGradientStops = new ValueString("age_gradient_stops", AgeGradient.DEFAULT);

    public ParticleEffectsModifier()
    {
        this.renderLayers.included.redefineDefault(DEFAULT_LAYERS);

        this.add(this.mode);
        this.add(this.particle);
        this.add(this.arguments);
        this.add(this.count);
        this.add(this.frequency);
        this.add(this.chance);
        this.add(this.areaMode);
        this.add(this.shape);
        this.add(this.radius);
        this.add(this.areaX);
        this.add(this.areaY);
        this.add(this.areaZ);
        this.add(this.offsetX);
        this.add(this.offsetY);
        this.add(this.offsetZ);
        this.add(this.velocityX);
        this.add(this.velocityY);
        this.add(this.velocityZ);
        this.add(this.scatter);
        this.add(this.seed);
        this.add(this.freezeAtBirth);
        this.add(this.ageGradient);
        this.add(this.ageGradientStops);
    }

    @Override
    public Link getType()
    {
        return ID;
    }

    @Override
    public void contributeParticleEffects(ParticleEffectsTarget target, ModifierEnv env)
    {
        LimbReach reach = LimbReach.of(this, env, target.prefix());

        if (this.isMuted() || !this.isOn(env) || reach.isNone())
        {
            return;
        }

        target.table().contribute(this.settings(env), reach.places(this), this.disableOnActors.get(), this.freezeAtBirth.get(), this.ageGradient.get() ? AgeGradient.parse(this.ageGradientStops.get()) : null, this.renderLayers.reach(), this.instanceId.get(), env.tick(),
            (tick) -> this.isOn(env.withTick(tick)) ? this.settings(env.withTick(tick)) : null);
    }

    private boolean isOn(ModifierEnv env)
    {
        return this.keyedFlag(env, "enabled", this.enabled.get());
    }

    /** Every parameter at the tick of the evaluation: the keyed value, or the stored one. */
    private ParticleEffectsSettings settings(ModifierEnv env)
    {
        return new ParticleEffectsSettings(
            this.keyedText(env, this.particle), this.keyedText(env, this.arguments),
            this.keyedFloat(env, "mode", this.mode.get()) >= 0.5F,
            Math.round(Math.max(0F, this.keyedFloat(env, "count", this.count.get()))),
            Math.max(1, Math.round(this.keyedFloat(env, "frequency", this.frequency.get()))),
            Math.max(0F, Math.min(1F, this.keyedFloat(env, "chance", this.chance.get()))),
            this.keyedFloat(env, "area_mode", this.areaMode.get()) >= 0.5F,
            Math.round(this.keyedFloat(env, "shape", this.shape.get())),
            Math.max(0F, this.keyedFloat(env, "radius", this.radius.get())),
            Math.max(0F, this.keyedFloat(env, "area_x", this.areaX.get())),
            Math.max(0F, this.keyedFloat(env, "area_y", this.areaY.get())),
            Math.max(0F, this.keyedFloat(env, "area_z", this.areaZ.get())),
            this.keyedFloat(env, "offset_x", this.offsetX.get()),
            this.keyedFloat(env, "offset_y", this.offsetY.get()),
            this.keyedFloat(env, "offset_z", this.offsetZ.get()),
            this.keyedFloat(env, "velocity_x", this.velocityX.get()),
            this.keyedFloat(env, "velocity_y", this.velocityY.get()),
            this.keyedFloat(env, "velocity_z", this.velocityZ.get()),
            Math.max(0F, this.keyedFloat(env, "scatter", this.scatter.get())),
            Math.round(this.keyedFloat(env, "seed", this.seed.get())));
    }

    /** A text of the modifier at the tick, from the track that carries its id; the stored one without keys. */
    private String keyedText(ModifierEnv env, ValueString stored)
    {
        return ModifierParamResolver.resolveString(env.keyContext(), env.maps(), this.instanceId.get(), stored.getId(), env.tick(), stored.get());
    }
}
