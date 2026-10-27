package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.film.replays.runtime.HandBobbingTimeline;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.PlayerAnimationAdapter;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Recorded animation metadata; shared by stubs and world actors. */
public final class PlayerAnimationChannels
{
    private final KeyframeChannel<String> pose = new KeyframeChannel<>("player_pose", KeyframeFactories.STRING);
    private final KeyframeChannel<Integer> flags = new KeyframeChannel<>("player_flags", KeyframeFactories.INTEGER);
    private final KeyframeChannel<Integer> useTicks = new KeyframeChannel<>("player_use_ticks", KeyframeFactories.INTEGER);
    private final KeyframeChannel<Integer> flightTicks = new KeyframeChannel<>("player_flight_ticks", KeyframeFactories.INTEGER);
    private final KeyframeChannel<Integer> deathTicks = new KeyframeChannel<>("player_death_ticks", KeyframeFactories.INTEGER);
    private final KeyframeChannel<Float> lean = new KeyframeChannel<>("player_lean", KeyframeFactories.FLOAT);
    private final KeyframeChannel<Float> swing = new KeyframeChannel<>("player_swing", KeyframeFactories.FLOAT);
    private final KeyframeChannel<Integer> swingDuration = new KeyframeChannel<>("player_swing_duration", KeyframeFactories.INTEGER);
    private final KeyframeChannel<Float> sleepYaw = new KeyframeChannel<>("player_sleep_yaw", KeyframeFactories.FLOAT);
    private final KeyframeChannel<Integer> age = new KeyframeChannel<>("player_age", KeyframeFactories.INTEGER);
    private final KeyframeChannel<Float> walkDistance = new KeyframeChannel<>("player_walk_distance", KeyframeFactories.FLOAT);
    private final KeyframeChannel<Float> strideDistance = new KeyframeChannel<>("player_stride_distance", KeyframeFactories.FLOAT);
    private final PlayerActionChannels actions = new PlayerActionChannels();

    public List<KeyframeChannel<?>> getChannels()
    {
        List<KeyframeChannel<?>> channels = new ArrayList<>(List.of(this.pose, this.flags, this.useTicks, this.flightTicks, this.deathTicks, this.lean, this.swing, this.swingDuration, this.sleepYaw, this.age, this.walkDistance, this.strideDistance));

        channels.addAll(this.actions.getChannels());

        return channels;
    }

    public void record(int tick, IEntity entity)
    {
        PlayerAnimationState state = entity.getPlayerAnimationState();

        this.insert(this.pose, tick, state.pose());
        this.insert(this.flags, tick, state.flags());
        this.insert(this.useTicks, tick, state.useTicks());
        this.insert(this.flightTicks, tick, state.flightTicks());
        this.insert(this.deathTicks, tick, state.deathTicks());
        this.insert(this.lean, tick, state.leaningPitch());
        this.insert(this.swing, tick, state.swingProgress());
        this.insert(this.swingDuration, tick, state.swingDuration());
        this.insert(this.sleepYaw, tick, state.sleepYaw());
        this.insert(this.age, tick, entity.getAge());

        boolean hold = false;

        for (EquipmentSlot slot : List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND))
        {
            hold |= entity.getEquipmentStack(slot).is(Items.CROSSBOW) && CrossbowItem.isCharged(entity.getEquipmentStack(slot));
        }

        this.actions.record(tick, state, PlayerAnimationAdapter.getUseAction(entity).name(), hold);
    }

    public void recordHandBobbing(int tick, float distance, float stride)
    {
        this.insert(this.walkDistance, tick, distance);
        this.insert(this.strideDistance, tick, stride);
    }

    public boolean isEmpty()
    {
        return this.pose.isEmpty() && this.actions.getChannels().stream().allMatch(KeyframeChannel::isEmpty);
    }

    public void apply(int tick, IEntity entity)
    {
        /* Old recordings keep the previous locomotion and action-clip behavior. */
        if (this.isEmpty())
        {
            entity.setPlayerAnimationState(null);

            return;
        }

        /* Sample the preceding frame explicitly so seeking has the same result as playback. */
        entity.setPlayerAnimationState(this.actions.apply(tick - 1, this.sample(tick - 1), entity.isSneaking()));
        entity.setPlayerAnimationState(this.actions.apply(tick, this.sample(tick), entity.isSneaking()));
        entity.setAge(this.age.interpolate(tick, tick));
    }

    public HandBobbingTimeline.Frame getHandBobbing(int tick)
    {
        return this.walkDistance.isEmpty() || this.strideDistance.isEmpty() ? null
            : new HandBobbingTimeline.Frame(this.walkDistance.interpolate(tick), this.strideDistance.interpolate(tick));
    }

    private PlayerAnimationState sample(int tick)
    {
        return new PlayerAnimationState(
            this.pose.interpolate(tick, "STANDING"), this.flags.interpolate(tick, 0),
            this.useTicks.interpolate(tick, 0), this.flightTicks.interpolate(tick, 0),
            this.deathTicks.interpolate(tick, 0), this.lean.interpolate(tick, 0F),
            this.swing.interpolate(tick, 0F), this.sleepYaw.interpolate(tick, 0F), "", "", Math.max(1, this.swingDuration.interpolate(tick, 6)));
    }

    private <T> void insert(KeyframeChannel<T> channel, int tick, T value)
    {
        int index = channel.insert(tick, value);

        /* Discrete state must never blend into an unrelated pose or flag bitset. */
        channel.getKeyframes().get(index).getInterpolation().setInterp(Interpolations.CONST);
    }
}
