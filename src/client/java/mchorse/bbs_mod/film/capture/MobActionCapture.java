package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.types.ActionClip;
import mchorse.bbs_mod.actions.types.AttackActionClip;
import mchorse.bbs_mod.actions.types.DamageActionClip;
import mchorse.bbs_mod.actions.types.SwipeActionClip;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.network.ServerNetwork;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;

/**
 * Writes the hits the server reports into the action clips of the captured mobs: a captured
 * attacker swings and hits, and a captured victim that nobody captured the attacker of is
 * damaged. The hits of the recording player are left out when its own recorded actions already
 * carry them, as playing both would hit twice.
 */
final class MobActionCapture
{
    private MobActionCapture()
    {}

    /** @param recordsActions whether the take records the actions of the player, its hits among them: the ones of the editor do not */
    static void handleCombat(Film film, int tick, MobCaptureRecorder capture, ProjectileCapture projectiles, boolean recordsActions, int victimId, int sourceId, int projectileId, float amount, byte kind)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;

        if (film == null || world == null || client.player == null || tick < 0 || amount <= 0F)
        {
            return;
        }

        if (!BBSSettings.recordingAutoCaptureMobActions.get() || recordsActions && sourceId == client.player.getId())
        {
            return;
        }

        Entity victim = world.getEntityById(victimId);
        int victimIndex = capture.replayIndexFor(victimId);
        int sourceIndex = sourceId >= 0 ? capture.replayIndexFor(sourceId) : -1;

        if (kind == ServerNetwork.MOB_COMBAT_KIND_MELEE && sourceIndex >= 0)
        {
            Replay attacker = replayAt(film, sourceIndex);

            if (attacker != null)
            {
                addClip(attacker, tick, new SwipeActionClip());

                /* Hitting an entity that is not in the film would hit the real one when the film plays */
                if (victimIndex >= 0 && victim != null)
                {
                    AttackActionClip clip = new AttackActionClip();

                    clip.damage.set(amount);
                    /* The victim is the replay of the film, not the entity that was hit: the clip must never reach a real one */
                    clip.target.replay.set(replayAt(film, victimIndex).getId());
                    /* The sound the victim made is a clip of its own: the hit of the film must not make another */
                    clip.capturedSounds.set(capture.recordsSounds());
                    addClip(attacker, tick, clip);
                }
            }

            return;
        }

        /* A projectile that is in the film flies and hits by itself when it plays: a damage clip would hurt twice */
        if (kind == ServerNetwork.MOB_COMBAT_KIND_PROJECTILE && projectileId >= 0 && projectiles.isCaptured(projectileId))
        {
            return;
        }

        Replay target = victimIndex >= 0 ? replayAt(film, victimIndex) : null;

        if (target != null)
        {
            DamageActionClip clip = new DamageActionClip();

            clip.damage.set(amount);
            clip.capturedSounds.set(capture.recordsSounds());
            addClip(target, tick, clip);
        }
    }

    private static Replay replayAt(Film film, int index)
    {
        return index >= 0 && index < film.replays.getList().size() ? film.replays.getList().get(index) : null;
    }

    private static void addClip(Replay replay, int tick, ActionClip clip)
    {
        BaseValue.edit(replay.actions, (actions) ->
        {
            clip.tick.set(tick);
            clip.duration.set(1);
            actions.addClip(clip);
        });
    }
}
