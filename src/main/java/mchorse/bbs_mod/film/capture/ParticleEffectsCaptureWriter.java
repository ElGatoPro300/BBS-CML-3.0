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
    /** What the id of a modifier that gives off the bursts of an entity (hearts, a cloud) starts with. */
    public static final String BURST_PREFIX = "capture-burst:";
    /** What the id of a modifier that gives off the particles of an emitter of the game (the totem, a critical hit) starts with. */
    public static final String EMITTER_PREFIX = "capture-emitter:";
    /** The tracks a take writes of a modifier. */
    private static final List<String> TRACKS = List.of("enabled", "chance", "count");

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

    /** The modifier a take made for the swirls of this effect on the form, or {@code null}. */
    public static ParticleEffectsModifier find(Form form, String particle, String arguments)
    {
        return find(form, ID_PREFIX, particle, arguments);
    }

    /** The modifier a take made for the bursts of this effect on the form, or {@code null}. */
    public static ParticleEffectsModifier findBurst(Form form, String particle, String arguments)
    {
        return find(form, BURST_PREFIX, particle, arguments);
    }

    /** The modifier a take made for the emitters of this effect on the form, or {@code null}. */
    public static ParticleEffectsModifier findEmitter(Form form, String particle, String arguments)
    {
        return find(form, EMITTER_PREFIX, particle, arguments);
    }

    private static ParticleEffectsModifier find(Form form, String prefix, String particle, String arguments)
    {
        for (Modifier modifier : form.modifiers.getList())
        {
            if (modifier instanceof ParticleEffectsModifier effects && effects.instanceId.get().startsWith(prefix)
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

    /**
     * Adds to the form the bursts of an entity: a modifier in the burst mode with no count of its own, so it gives nothing until the
     * take keys a count, from an own area that the take sets again when it ends.
     *
     * @param onActor whether the replay is an actor, which makes the same particles itself
     */
    public static ParticleEffectsModifier addBurst(Form form, String particle, String arguments, boolean onActor)
    {
        ParticleEffectsModifier modifier = new ParticleEffectsModifier();

        modifier.instanceId.set(BURST_PREFIX + UUID.randomUUID());
        modifier.particle.set(particle);
        modifier.arguments.set(arguments);
        modifier.mode.set(1F);
        modifier.count.set(0F);
        modifier.areaMode.set(1F);
        modifier.shape.set(1F);
        modifier.disableOnActors.set(onActor);
        modifier.configureForForm(form);
        form.modifiers.addModifier(modifier);

        return modifier;
    }

    /**
     * How big the sphere of an emitter of the game is, in blocks. The game makes each particle of an emitter in a ball of a quarter
     * of a block around the middle of the entity, and a quarter of its height up and down: one radius is the mean of both.
     */
    public static float emitterRadius(float height)
    {
        return 0.25F * (1F + Math.max(0F, height)) / 2F;
    }

    /**
     * Adds to the form the emitter of the game for an effect: about eight particles a tick (16 tries in a ball, half of them in it),
     * from a sphere around the middle of the entity, pushed a little up and in every direction. It is switched on and off by its
     * track for the age of the emitter.
     *
     * @param height  the height of the entity, which the middle and the size of the sphere come from
     * @param onActor whether the replay is an actor, which makes the same particles itself
     */
    public static ParticleEffectsModifier addEmitter(Form form, String particle, String arguments, float height, boolean onActor)
    {
        ParticleEffectsModifier modifier = new ParticleEffectsModifier();

        modifier.instanceId.set(EMITTER_PREFIX + UUID.randomUUID());
        modifier.particle.set(particle);
        modifier.arguments.set(arguments);
        modifier.mode.set(0F);
        modifier.count.set(8F);
        modifier.frequency.set(1F);
        modifier.chance.set(1F);
        modifier.areaMode.set(1F);
        modifier.shape.set(2F);
        modifier.radius.set(emitterRadius(height));
        modifier.offsetY.set(Math.max(0F, height) / 2F);
        modifier.velocityY.set(0.2F);
        modifier.scatter.set(0.6F);
        modifier.disableOnActors.set(onActor);
        modifier.configureForForm(form);
        form.modifiers.addModifier(modifier);

        return modifier;
    }

    /**
     * Keys a burst of {@code count} particles at a tick: nothing the tick before and the tick after, so the count goes above 0 for
     * that tick only, which is what starts a burst.
     */
    public static void keyBurst(ModifierKeyframeMaps maps, Modifier modifier, float tick, int count)
    {
        RopeCaptureWriter.key(maps, modifier, "count", tick - 1F, 0F);
        RopeCaptureWriter.key(maps, modifier, "count", tick, count);
        RopeCaptureWriter.key(maps, modifier, "count", tick + 1F, 0F);
    }

    /** Sets the own area and the push of the bursts of a modifier from what a take saw. */
    public static void applyBursts(ParticleEffectsModifier modifier, BurstArea area, float velocityX, float velocityY, float velocityZ)
    {
        modifier.areaX.set(area.halfX());
        modifier.areaY.set(area.halfY());
        modifier.areaZ.set(area.halfZ());
        modifier.offsetX.set(area.centerX());
        modifier.offsetY.set(area.centerY());
        modifier.offsetZ.set(area.centerZ());
        modifier.velocityX.set(velocityX);
        modifier.velocityY.set(velocityY);
        modifier.velocityZ.set(velocityZ);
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
