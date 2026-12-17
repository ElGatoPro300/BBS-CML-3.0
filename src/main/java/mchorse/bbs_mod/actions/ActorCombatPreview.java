package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.ActionClip;
import mchorse.bbs_mod.actions.types.AttackActionClip;
import mchorse.bbs_mod.actions.types.DamageActionClip;
import mchorse.bbs_mod.entity.ActorInvulnerabilityTrack;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.groups.ReplayGroups;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Dry run of the attack and damage clips of a film up to a tick, without touching the world.
 *
 * <p>Seeking and restarting do not execute world actions, so an actor that took three hits before
 * the playhead would otherwise come back at full health. The same victim is worked out from the
 * recorded poses instead: the targeted position of an attack, or the ray from the attacker's eyes,
 * against the other actor replays sampled at that tick.</p>
 */
public final class ActorCombatPreview
{
    /** Same reach as the attack clip. */
    private static final double REACH = 6D;
    private static final double EYE_HEIGHT = 1.62D;
    private static final double MARGIN = 0.1D;

    /** The damage an actor replay took, and the tick of the hit that killed it, or -1. */
    public record Result(float damage, int lethalTick)
    {}

    private ActorCombatPreview()
    {}

    /**
     * @param health the maximum health of every actor replay that can be hurt, by replay id
     * @return what each of them took from the clips that run before {@code tick}
     */
    public static Map<String, Result> compute(Film film, int exception, int tick, Map<String, Float> health)
    {
        List<Replay> replays = film.replays.getList();
        List<Replay> attackers = new ArrayList<>();
        List<ActionClip> clips = new ArrayList<>();

        for (int i = 0; i < replays.size(); i++)
        {
            Replay replay = replays.get(i);

            if (i == exception || !ReplayGroups.isEnabled(replay))
            {
                continue;
            }

            for (Clip clip : replay.actions.get())
            {
                if (clip instanceof ActionClip action && action.enabled.get() && (action instanceof AttackActionClip || action instanceof DamageActionClip))
                {
                    attackers.add(replay);
                    clips.add(action);
                }
            }
        }

        Map<String, Float> taken = new HashMap<>();
        Map<String, Integer> lethal = new HashMap<>();

        for (int t = 0; t < tick; t++)
        {
            for (int i = 0; i < clips.size(); i++)
            {
                Replay replay = attackers.get(i);
                ActionClip clip = clips.get(i);

                if (!fires(clip, replay.getTick(t)))
                {
                    continue;
                }

                String victim = clip instanceof DamageActionClip ? replay.getId() : victimOf((AttackActionClip) clip, replay, replays, health, t);
                float amount = clip instanceof DamageActionClip damage ? damage.damage.get() : ((AttackActionClip) clip).damage.get();

                if (victim == null || amount <= 0F || !health.containsKey(victim))
                {
                    continue;
                }

                Replay hurt = film.replays.get(victim) instanceof Replay found ? found : null;

                if (hurt == null || isInvulnerable(hurt, hurt.getTick(t)) || taken.getOrDefault(victim, 0F) >= health.get(victim))
                {
                    continue;
                }

                float total = taken.merge(victim, amount, Float::sum);

                if (total >= health.get(victim))
                {
                    lethal.put(victim, t);
                }
            }
        }

        Map<String, Result> results = new HashMap<>();

        for (Map.Entry<String, Float> entry : taken.entrySet())
        {
            results.put(entry.getKey(), new Result(entry.getValue(), lethal.getOrDefault(entry.getKey(), -1)));
        }

        return results;
    }

    /** The same rule as {@link ActionClip#apply}: inside its range, on its tick or every frequency ticks. */
    private static boolean fires(ActionClip clip, int tick)
    {
        if (!clip.isGlobal() && !clip.isInside(tick))
        {
            return false;
        }

        int relative = tick - clip.tick.get();
        int frequency = clip.frequency.get();

        return frequency == 0 ? relative == 0 : relative % frequency == 0;
    }

    private static boolean isInvulnerable(Replay replay, int tick)
    {
        if (replay.keyframes.get(ActorInvulnerabilityTrack.TRACK) instanceof KeyframeChannel<?> channel && !channel.isEmpty())
        {
            return channel.interpolate(tick) instanceof Number value && value.doubleValue() > 0D;
        }

        Form form = replay.form.get();

        return form != null && form.filmInvulnerable.get();
    }

    private static String victimOf(AttackActionClip clip, Replay attacker, List<Replay> replays, Map<String, Float> health, int tick)
    {
        boolean targeted = !clip.target.type.get().isEmpty();

        if (targeted && !clip.target.type.get().equals(EntityType.getKey(BBSMod.ACTOR_ENTITY).toString()))
        {
            return null;
        }

        int local = attacker.getTick(tick);
        Vec3 origin = new Vec3(attacker.keyframes.x.interpolate(local), attacker.keyframes.y.interpolate(local) + EYE_HEIGHT, attacker.keyframes.z.interpolate(local));
        Vec3 end = origin.add(Vec3.directionFromRotation(attacker.keyframes.pitch.interpolate(local).floatValue(), attacker.keyframes.yaw.interpolate(local).floatValue()).scale(REACH));
        Vec3 aim = new Vec3(clip.target.x.get(), clip.target.y.get(), clip.target.z.get());
        double radius = clip.target.radius.get();
        String best = null;
        double bestDistance = Double.MAX_VALUE;

        for (Replay replay : replays)
        {
            if (replay == attacker || !ReplayGroups.isEnabled(replay) || !replay.actor.get() || !health.containsKey(replay.getId()))
            {
                continue;
            }

            int at = replay.getTick(tick);
            Vec3 position = new Vec3(replay.keyframes.x.interpolate(at), replay.keyframes.y.interpolate(at), replay.keyframes.z.interpolate(at));
            double distance;

            if (targeted)
            {
                distance = position.distanceToSqr(aim);

                if (distance > radius * radius)
                {
                    continue;
                }
            }
            else
            {
                Form form = replay.form.get();
                double width = form != null && form.hitbox.get() ? form.hitboxWidth.get() : 0.6D;
                double height = form != null && form.hitbox.get() ? form.hitboxHeight.get() : 1.8D;
                AABB box = new AABB(position.x - width / 2D, position.y, position.z - width / 2D, position.x + width / 2D, position.y + height, position.z + width / 2D).inflate(MARGIN);
                Optional<Vec3> hit = box.clip(origin, end);

                if (hit.isEmpty())
                {
                    continue;
                }

                distance = hit.get().distanceToSqr(origin);
            }

            if (distance < bestDistance)
            {
                bestDistance = distance;
                best = replay.getId();
            }
        }

        return best;
    }
}
