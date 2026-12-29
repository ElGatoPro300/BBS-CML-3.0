package mchorse.bbs_mod.modifiers.types.sound;

import mchorse.bbs_mod.audio.SoundBand;
import mchorse.bbs_mod.film.variables.FilmVariablesLookup;
import mchorse.bbs_mod.film.variables.SoundLevels;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.formula.AxisModifier;
import mchorse.bbs_mod.modifiers.formula.FormulaMath;
import mchorse.bbs_mod.modifiers.formula.FormulaPoseApplier;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.MathUtils;

/** Moves, turns or sizes its targets with how loud the sound of the film is. Outside of a film there is no sound, so it does nothing. */
public class SoundModifier extends AxisModifier
{
    /** The file it listens to, or null for all the audio clips of the film. */
    public final ValueLink source = new ValueLink("source", null);
    public final ValueInt band = new ValueInt("band", SoundBand.ALL.ordinal(), 0, SoundBand.values().length - 1);
    public final ValueFloat smoothing = new ValueFloat("smoothing", SoundLevels.SMOOTHING, 0F, 1F);
    /** How loud it has to be to do something; from there on, it goes from 0 to 1. */
    public final ValueFloat threshold = new ValueFloat("threshold", 0F, 0F, 1F);
    public final ValueFloat strengthX = new ValueFloat("strength_x", 0F);
    public final ValueFloat strengthY = new ValueFloat("strength_y", 0.5F);
    public final ValueFloat strengthZ = new ValueFloat("strength_z", 0F);

    public SoundModifier()
    {
        this.add(this.source);
        this.add(this.band);
        this.add(this.smoothing);
        this.add(this.threshold);
        this.add(this.strengthX);
        this.add(this.strengthY);
        this.add(this.strengthZ);
    }

    @Override
    public FormulaPoseApplier.Operation operation()
    {
        return FormulaPoseApplier.Operation.ADD;
    }

    @Override
    public FormulaMath.Values evaluation(ModifierEnv env)
    {
        double level = this.getLevel(env);
        double x = level * this.resolve(this.strengthX, env);
        double y = level * this.resolve(this.strengthY, env);
        double z = level * this.resolve(this.strengthZ, env);

        return (axis, base) -> axis == 0 ? x : axis == 1 ? y : z;
    }

    private double getLevel(ModifierEnv env)
    {
        FilmVariablesLookup film = env.maps() == null ? FilmVariablesLookup.NONE : env.maps().variablesAt(env.tick());
        double level = film.sound(this.source.get(), SoundBand.get(this.band.get()), MathUtils.clamp(this.resolve(this.smoothing, env), 0F, 1F));
        double threshold = MathUtils.clamp(this.resolve(this.threshold, env), 0F, 1F);

        return level <= threshold ? 0D : (level - threshold) / (1D - threshold);
    }

    private float resolve(ValueFloat value, ModifierEnv env)
    {
        return ModifierParamResolver.resolveFloatHost(env.keyContext(), env.maps(), this.instanceId.get(), value.getId(), env.tick(), value.get());
    }

    @Override
    public Link getType()
    {
        return SoundModifierType.ID;
    }
}
