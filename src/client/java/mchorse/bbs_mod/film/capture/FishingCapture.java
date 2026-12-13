package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.client.renderer.item.FishingRods;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.mixin.FishingBobberEntityAccessor;
import mchorse.bbs_mod.modifiers.rope.FishState;
import mchorse.bbs_mod.modifiers.rope.FishingLineModifier;
import mchorse.bbs_mod.modifiers.rope.RopeDestination;
import mchorse.bbs_mod.modifiers.rope.RopeHand;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.CollectionUtils;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.network.packet.s2c.play.ParticleS2CPacket;
import net.minecraft.particle.ParticleType;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.FluidTags;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Records the casts of the players of a take as Fishing line modifiers: one on the replay of each,
 * switched on while their bobber is out. It goes to the point of the bobber, or to the replay of
 * what the bobber hooks. The bite is told by the bobber; the wait and the wake of the fish that
 * comes are only on the server, so they are read from the particles it sends, which reach a player
 * within 32 blocks.
 */
final class FishingCapture
{
    /** How far from a bobber its fish splashes: the wake of the game starts 8 blocks away at most. */
    private static final double REACH = 9D;
    private static final double REACH_HEIGHT = 2D;
    /** The ticks a wake goes on without a new particle of it. */
    private static final int WAKE_TICKS = 2;
    /** The sounds of the rod and of the bobber, which the line plays. */
    private static final String ROD_SOUNDS = "minecraft:entity.fishing_bobber.";
    private static final String WATER_SOUND = "minecraft:entity.generic.splash";
    private static final double SOUND_REACH = 1D;

    /** The last of the wake seen of a bobber. */
    private static final class Wake
    {
        private float direction;
        private float distance;
        private int age = WAKE_TICKS + 1;
    }

    private record Line(Replay owner, FishingLineModifier modifier)
    {}

    /** The line of each player of the take that has cast, by the index of the replay. */
    private final Map<Integer, Line> lines = new HashMap<>();
    /** The bobbers that are out. */
    private final Map<FishingBobberEntity, Wake> bobbers = new HashMap<>();
    /** The first tick of the take that was looked at, -1 before it. */
    private int startTick = -1;

    void clear()
    {
        this.lines.clear();
        this.bobbers.clear();
        this.startTick = -1;
    }

    /** The take is over: the tracks that were keyed every tick keep only the keys that tell something. */
    void finish()
    {
        this.lines.values().forEach((line) -> BaseValue.edit(line.owner().modifierKeyframes,
            (maps) -> RopeCaptureWriter.thin(maps, line.modifier())));
    }

    /** @param playerReplayIndex the replay the recording player is recorded in */
    void record(MobCaptureRecorder recorder, Film film, int tick, int playerReplayIndex)
    {
        ClientWorld world = MinecraftClient.getInstance().world;
        ClientPlayerEntity self = MinecraftClient.getInstance().player;

        if (film == null || world == null || self == null || tick < 0)
        {
            return;
        }

        if (this.startTick < 0)
        {
            this.startTick = tick;
        }

        Map<FishingBobberEntity, Wake> out = new HashMap<>();
        Set<Integer> fishing = new HashSet<>();

        for (PlayerEntity player : world.getPlayers())
        {
            int index = player == self ? playerReplayIndex : recorder.replayIndexFor(player.getId());
            Replay replay = CollectionUtils.getSafe(film.replays.getList(), index);
            FishingBobberEntity bobber = player.fishHook == null || player.fishHook.isRemoved() ? null : player.fishHook;

            if (replay == null)
            {
                continue;
            }

            /* The line an earlier take left is followed from the start, so that this one takes its place all along */
            if (!this.lines.containsKey(index))
            {
                Form form = replay.form.get();
                FishingLineModifier earlier = form == null ? null : RopeCaptureWriter.findLine(form);

                if (earlier != null)
                {
                    this.lines.put(index, new Line(replay, earlier));
                }
            }

            if (bobber == null)
            {
                continue;
            }

            Wake wake = this.bobbers.getOrDefault(bobber, new Wake());
            Line line = this.lines.get(index);

            out.put(bobber, wake);
            fishing.add(index);

            if (line == null)
            {
                line = this.add(recorder, film, replay);
                this.lines.put(index, line);

                /* A line made in the middle of the take was not there before it */
                if (tick > this.startTick)
                {
                    this.turn(line, this.startTick, false);
                }
            }

            if (line.modifier().isMuted())
            {
                FishingLineModifier hidden = line.modifier();

                BaseValue.edit(replay.form, (value) -> RopeCaptureWriter.show(hidden));
                MobCaptureRecorder.refreshFilmUi(film);
            }

            int caught = this.caughtBy(recorder, bobber, self, playerReplayIndex);

            this.write(line, player, bobber, wake, CollectionUtils.getSafe(film.replays.getList(), caught), world, tick);
            this.turn(line, tick, true);
            wake.age += 1;
        }

        this.lines.forEach((index, line) ->
        {
            if (!fishing.contains(index))
            {
                this.turn(line, tick, false);
            }
        });
        this.bobbers.clear();
        this.bobbers.putAll(out);
    }

    /** @return whether the lines of the take play the sound themselves, so it is not recorded apart */
    boolean playsSound(String id, double x, double y, double z)
    {
        if (id.startsWith(ROD_SOUNDS))
        {
            return true;
        }

        return id.equals(WATER_SOUND)
            && this.bobbers.keySet().stream().anyMatch((bobber) -> bobber.squaredDistanceTo(x, y, z) <= SOUND_REACH * SOUND_REACH);
    }

    /** @return whether the particles are the ones of the fish of a bobber of the take */
    boolean particles(ParticleS2CPacket packet)
    {
        ParticleType<?> type = packet.getParameters().getType();

        if (type != ParticleTypes.FISHING && type != ParticleTypes.BUBBLE && type != ParticleTypes.SPLASH)
        {
            return false;
        }

        FishingBobberEntity nearest = null;
        double reach = REACH * REACH;

        for (FishingBobberEntity bobber : this.bobbers.keySet())
        {
            double x = packet.getX() - bobber.getX();
            double z = packet.getZ() - bobber.getZ();

            if (x * x + z * z <= reach && Math.abs(packet.getY() - bobber.getY()) <= REACH_HEIGHT)
            {
                nearest = bobber;
                reach = x * x + z * z;
            }
        }

        if (nearest == null)
        {
            return false;
        }

        /* The wake is the one pushed particle by particle; the burst of the bite comes as a count of them */
        if (type == ParticleTypes.FISHING && packet.getCount() == 0)
        {
            Wake wake = this.bobbers.get(nearest);
            double x = packet.getX() - nearest.getX();
            double z = packet.getZ() - nearest.getZ();

            wake.direction = (float) Math.toDegrees(Math.atan2(x, z));
            wake.distance = Math.max(0.01F, (float) Math.sqrt(x * x + z * z));
            wake.age = 0;
        }

        return true;
    }

    /** The replay of what the bobber hooks, -1 when it hooks nothing of the film. */
    private int caughtBy(MobCaptureRecorder recorder, FishingBobberEntity bobber, ClientPlayerEntity self, int playerReplayIndex)
    {
        Entity hooked = bobber.getHookedEntity();

        if (hooked == null)
        {
            return -1;
        }

        return hooked == self ? playerReplayIndex : recorder.replayIndexFor(hooked.getId());
    }

    /** Gives the replay the line of its first cast. */
    private Line add(MobCaptureRecorder recorder, Film film, Replay replay)
    {
        FishingLineModifier[] added = new FishingLineModifier[1];

        LeashCapture.formOf(replay);
        BaseValue.edit(replay.form, (value) -> added[0] = RopeCaptureWriter.addLine(value.get()));
        MobCaptureRecorder.refreshFilmUi(film);

        return new Line(replay, added[0]);
    }

    private void write(Line line, PlayerEntity player, FishingBobberEntity bobber, Wake wake, Replay caught, ClientWorld world, int tick)
    {
        boolean main = FishingRods.is(player.getMainHandStack());
        RopeDestination destination = caught == null ? RopeDestination.POINT : RopeDestination.ENTITY;
        String uid = caught == null ? "" : caught.ensureUid();
        FishState state;

        if (((FishingBobberEntityAccessor) bobber).bbs$isCaughtFish())
        {
            state = FishState.BITE;
        }
        else if (wake.age <= WAKE_TICKS)
        {
            state = FishState.APPROACHING;
        }
        else
        {
            boolean wet = bobber.isTouchingWater() || world.getFluidState(bobber.getBlockPos()).isIn(FluidTags.WATER);

            state = wet ? FishState.WAITING : FishState.NONE;
        }

        BaseValue.edit(line.owner().modifierKeyframes, (maps) ->
        {
            FishingLineModifier modifier = line.modifier();

            RopeCaptureWriter.key(maps, modifier, "hand", tick, (main ? RopeHand.MAIN : RopeHand.OFF).ordinal());
            RopeCaptureWriter.key(maps, modifier, "destination_mode", tick, destination.ordinal());
            RopeCaptureWriter.keyText(maps, modifier, "destination_replay", tick, uid);
            RopeCaptureWriter.key(maps, modifier, "point_x", tick, (float) bobber.getX());
            RopeCaptureWriter.key(maps, modifier, "point_y", tick, (float) bobber.getY());
            RopeCaptureWriter.key(maps, modifier, "point_z", tick, (float) bobber.getZ());
            RopeCaptureWriter.key(maps, modifier, "particle_state", tick, state.ordinal());

            if (state == FishState.APPROACHING)
            {
                RopeCaptureWriter.key(maps, modifier, "wake_direction", tick, wake.direction);
                RopeCaptureWriter.key(maps, modifier, "wake_distance", tick, wake.distance);
            }
        });
    }

    private void turn(Line line, int tick, boolean on)
    {
        RopeCaptureWriter.turn(line.owner().modifierKeyframes, line.modifier(), tick, on);
    }
}
