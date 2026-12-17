package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsModifier;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;
import java.util.UUID;

/**
 * The particle effects a take captures, as modifiers: one per effect on the form of what gives it off, found again when the same
 * effect comes back and switched on and off on its enabled track, with its chance keyed when it changes. Pure Java.
 */
public final class ParticleEffectsCaptureWriter
{
    /** What the id of a modifier made by a take starts with, so the ones made by hand are left alone. */
    public static final String ID_PREFIX = "capture-swirl:";
    /** The tracks a take writes of a modifier. */
    private static final List<String> TRACKS = List.of("enabled", "chance");

    private ParticleEffectsCaptureWriter()
    {}

    /**
     * How likely each swirl of a potion is in a tick, as the game makes them: one in {@code 4} ticks (15 while invisible), 5 times
     * fewer when every effect is ambient, and when it happens one of the effects of the list is picked at random.
     *
     * @param total the effects in the list of the entity
     * @param count how many of them are this one (the same colour twice weighs double)
     */
    public static float swirlChance(boolean invisible, boolean ambient, int total, int count)
    {
        if (total <= 0 || count <= 0)
        {
            return 0F;
        }

        return (float) count / ((invisible ? 15 : 4) * (ambient ? 5 : 1) * total);
    }

    /** The modifier a take made for this effect on the form, or {@code null}. */
    public static ParticleEffectsModifier find(Form form, String particle, String arguments)
    {
        for (Modifier modifier : form.modifiers.getList())
        {
            if (modifier instanceof ParticleEffectsModifier effects && effects.instanceId.get().startsWith(ID_PREFIX)
                && effects.particle.get().equals(particle) && effects.arguments.get().equals(arguments))
            {
                return effects;
            }
        }

        return null;
    }

    /**
     * Adds to the form the swirl of a take: the potion values (one particle a tick with a chance, from the whole hitbox), with
     * the chance the game has now.
     *
     * @param onActor whether the replay is an actor, which gives the swirl off itself, so the modifier is made to do nothing there
     */
    public static ParticleEffectsModifier add(Form form, String particle, String arguments, float chance, boolean onActor)
    {
        ParticleEffectsModifier modifier = new ParticleEffectsModifier();

        modifier.instanceId.set(ID_PREFIX + UUID.randomUUID());
        modifier.particle.set(particle);
        modifier.arguments.set(arguments);
        modifier.mode.set(0F);
        modifier.count.set(1F);
        modifier.frequency.set(1F);
        modifier.chance.set(chance);
        modifier.areaMode.set(0F);
        modifier.disableOnActors.set(onActor);
        modifier.configureForForm(form);
        form.modifiers.addModifier(modifier);

        return modifier;
    }

    /** Keys the chance of a modifier at a tick; a tick before it keeps the old value, so the change is a step and not a slope. */
    public static void keyChance(ModifierKeyframeMaps maps, Modifier modifier, float tick, Float before, float chance)
    {
        if (before != null)
        {
            RopeCaptureWriter.key(maps, modifier, "chance", tick - 1F, before);
        }

        RopeCaptureWriter.key(maps, modifier, "chance", tick, chance);
    }

    /** Drops the keys that say nothing, after a take keyed a track at each change. */
    public static void thin(ModifierKeyframeMaps maps, Modifier modifier)
    {
        for (String param : TRACKS)
        {
            KeyframeChannel<?> channel = maps.get(ModifierKeyframePaths.path(modifier.instanceId.get(), param));

            if (channel != null)
            {
                channel.simplify();
            }
        }
    }
}
