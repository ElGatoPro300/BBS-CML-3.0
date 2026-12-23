package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.AnchorForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.rope.LeashModifier;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.LeashKnotEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Records who holds the leads during a take. A lead becomes a Leash modifier on the replay of the
 * one who holds it, going to the replay of the mob; one tied to a fence goes on the mob, to the
 * point of the knot, and the knot is captured with it so the film shows it. Only the changes are
 * written. What a captured entity or the recording player leads is captured with it, and so is who
 * leads a captured mob, unless the setting that captures mobs by themselves is off.
 */
final class LeashCapture
{
    /** A lead that is on: the replay with the modifier, and the modifier. */
    private record Link(Replay owner, LeashModifier modifier)
    {}

    /** The leads that are on, by the id of the mob that is led. */
    private final Map<Integer, Link> links = new HashMap<>();
    /** The first tick of the take that was looked at, -1 before it. */
    private int startTick = -1;

    void clear()
    {
        this.links.clear();
        this.startTick = -1;
    }

    /** @param playerReplayIndex the replay the player is recorded in */
    void record(MobCaptureRecorder recorder, Film film, int tick, int playerReplayIndex)
    {
        ClientWorld world = MinecraftClient.getInstance().world;
        ClientPlayerEntity player = MinecraftClient.getInstance().player;

        if (film == null || world == null || player == null || tick < 0)
        {
            return;
        }

        if (this.startTick < 0)
        {
            this.startTick = tick;
        }

        List<MobEntity> led = new ArrayList<>();

        for (Entity entity : world.getEntities())
        {
            if (entity instanceof MobEntity mob && mob.isAlive() && mob.getHoldingEntity() != null && !mob.getHoldingEntity().isRemoved())
            {
                led.add(mob);
            }
        }

        Set<Integer> held = new HashSet<>();

        for (MobEntity mob : led)
        {
            if (this.follow(recorder, film, tick, mob, player, playerReplayIndex))
            {
                held.add(mob.getId());
            }
        }

        Iterator<Map.Entry<Integer, Link>> iterator = this.links.entrySet().iterator();

        while (iterator.hasNext())
        {
            Map.Entry<Integer, Link> entry = iterator.next();

            if (!held.contains(entry.getKey()))
            {
                this.turn(entry.getValue(), tick, false);
                iterator.remove();
            }
        }
    }

    /** Keeps the modifier of the lead of this mob up to date; false when the lead is not part of the film. */
    private boolean follow(MobCaptureRecorder recorder, Film film, int tick, MobEntity mob, ClientPlayerEntity player, int playerReplayIndex)
    {
        Entity holder = mob.getHoldingEntity();
        boolean knot = holder instanceof LeashKnotEntity;
        boolean byPlayer = holder == player;

        if (recorder.replayIndexFor(mob.getId()) < 0)
        {
            /* A mob that was not picked comes into the film when the film leads it */
            if (!MobCaptureRecorder.isEnabled() || !byPlayer && recorder.replayIndexFor(holder.getId()) < 0)
            {
                return false;
            }

            recorder.tryCapture(film, tick, mob);
        }

        if (!knot && !byPlayer && recorder.replayIndexFor(holder.getId()) < 0 && MobCaptureRecorder.isEnabled())
        {
            recorder.tryCapture(film, tick, holder);
        }

        List<Replay> replays = film.replays.getList();
        Replay led = CollectionUtils.getSafe(replays, recorder.replayIndexFor(mob.getId()));
        Replay owner = knot ? led : CollectionUtils.getSafe(replays, byPlayer ? playerReplayIndex : recorder.replayIndexFor(holder.getId()));

        if (led == null || owner == null)
        {
            return false;
        }

        if (knot)
        {
            this.captureKnot(recorder, film, tick, holder);
        }

        Form form = formOf(owner);
        String uid = knot ? "" : led.ensureUid();
        Vec3d point = knot ? holder.getLeashPos(1F) : null;
        LeashModifier modifier = knot
            ? RopeCaptureWriter.findToPoint(form, point.x, point.y, point.z)
            : RopeCaptureWriter.findToReplay(form, uid);
        Link current = this.links.get(mob.getId());

        if (current != null && current.owner() == owner && current.modifier() == modifier)
        {
            return true;
        }

        if (current != null)
        {
            this.turn(current, tick, false);
        }

        boolean created = modifier == null;

        if (!created && modifier.isMuted())
        {
            LeashModifier hidden = modifier;

            BaseValue.edit(owner.form, (value) -> RopeCaptureWriter.show(hidden));
            MobCaptureRecorder.refreshFilmUi(film);
        }

        if (created)
        {
            modifier = add(owner, mob, uid, point);
            /* The editor draws copies of the forms: it makes them again to show the new modifier */
            MobCaptureRecorder.refreshFilmUi(film);
        }

        Link link = new Link(owner, modifier);

        /* A rope made in the middle of the take was not there before it */
        if (created && tick > this.startTick)
        {
            this.turn(link, this.startTick, false);
        }

        this.turn(link, tick, true);
        this.links.put(mob.getId(), link);

        return true;
    }

    /** One replay for the knot, however many mobs are tied to it; the take hides it once it is gone. */
    private void captureKnot(MobCaptureRecorder recorder, Film film, int tick, Entity knot)
    {
        if (recorder.replayIndexFor(knot.getId()) >= 0 || !recorder.tryCapture(film, tick, knot) || tick <= this.startTick)
        {
            return;
        }

        /* Tied in the middle of the take: there was no knot before */
        BaseValue.edit(film.replays, (replays) -> MobDeathCapture.appear(replays.getList().get(recorder.replayIndexFor(knot.getId())), tick));
    }

    private void turn(Link link, int tick, boolean on)
    {
        RopeCaptureWriter.turn(link.owner().modifierKeyframes, link.modifier(), tick, on);
    }

    /** The form that takes the modifiers of a replay; one without a form gets one that draws nothing. */
    static Form formOf(Replay replay)
    {
        if (replay.form.get() == null)
        {
            BaseValue.edit(replay.form, (value) -> value.set(new AnchorForm()));
        }

        return replay.form.get();
    }

    private static LeashModifier add(Replay owner, MobEntity mob, String uid, Vec3d point)
    {
        LeashModifier[] added = new LeashModifier[1];

        BaseValue.edit(owner.form, (value) ->
        {
            if (point == null)
            {
                added[0] = RopeCaptureWriter.addToReplay(value.get(), uid);
            }
            else
            {
                Vec3d start = ledOffset(mob);

                added[0] = RopeCaptureWriter.addToPoint(value.get(), point.x, point.y, point.z, (float) start.x, (float) start.y, (float) start.z);
            }
        });

        return added[0];
    }

    /** From the point a mob would hold a lead with to the one it is led by, turned with its body. */
    private static Vec3d ledOffset(MobEntity mob)
    {
        Vec3d holds = mob.getLeashPos(1F).subtract(mob.getLerpedPos(1F)).rotateY(MathUtils.toRad(mob.getBodyYaw()));

        return mob.getLeashOffset(1F).subtract(holds);
    }
}
