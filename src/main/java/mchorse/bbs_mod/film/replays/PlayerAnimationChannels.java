package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.film.replays.runtime.HandBobbingTimeline;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.entities.PlayerAnimationAdapter;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.Items;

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
    private final KeyframeChannel<Float> sleepYaw = new KeyframeChannel<>("player_sleep_yaw", KeyframeFactories.FLOAT);
    private final KeyframeChannel<Integer> age = new KeyframeChannel<>("player_age", KeyframeFactories.INTEGER);
    private final KeyframeChannel<Float> walkDistance = new KeyframeChannel<>("player_walk_distance", KeyframeFactories.FLOAT);
    private final KeyframeChannel<Float> strideDistance = new KeyframeChannel<>("player_stride_distance", KeyframeFactories.FLOAT);
    private final PlayerActionChannels actions = new PlayerActionChannels();

    public List<KeyframeChannel<?>> getChannels()
    {
        List<KeyframeChannel<?>> channels = new ArrayList<>(List.of(this.pose, this.flags, this.useTicks, this.flightTicks, this.deathTicks, this.lean, this.swing, this.sleepYaw, this.age, this.walkDistance, this.strideDistance));

        channels.addAll(this.actions.getChannels());

        return channels;
    }

    public void record(int tick, IEntity entity)
    {
        this.record(tick, entity, false);
    }

    /**
     * @param changedOnly whether a state that is the one the channel already holds is not written again: every keyframe of
     *     these channels is constant (the state holds until the next one), so nothing is lost
     */
    public void record(int tick, IEntity entity, boolean changedOnly)
    {
        PlayerAnimationState state = entity.getPlayerAnimationState();

        this.insert(this.pose, tick, state.pose(), changedOnly);
        this.insert(this.flags, tick, state.flags(), changedOnly);
        this.insert(this.useTicks, tick, state.useTicks(), changedOnly);
        this.insert(this.flightTicks, tick, state.flightTicks(), changedOnly);
        this.insert(this.deathTicks, tick, state.deathTicks(), changedOnly);
        this.insert(this.lean, tick, state.leaningPitch(), changedOnly);
        this.insert(this.swing, tick, state.swingProgress(), changedOnly);
        this.insert(this.sleepYaw, tick, state.sleepYaw(), changedOnly);
        this.insert(this.age, tick, entity.getAge(), changedOnly);

        if (entity instanceof MCEntity adapter && adapter.getMcEntity() instanceof PlayerEntity player)
        {
            this.insert(this.walkDistance, tick, player.horizontalSpeed, changedOnly);
            this.insert(this.strideDistance, tick, player.strideDistance, changedOnly);
        }
        boolean hold = false;

        for (EquipmentSlot slot : List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND))
        {
            hold |= entity.getEquipmentStack(slot).isOf(Items.CROSSBOW) && CrossbowItem.isCharged(entity.getEquipmentStack(slot));
        }

        this.actions.record(tick, state, PlayerAnimationAdapter.getUseAction(entity).name(), hold, changedOnly);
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
        this.applyAge(tick, entity);
    }

    /**
     * The age is the clock of the procedural animations, so it keeps counting from the last recorded one: holding it,
     * as the other states are held, would freeze them past the end of a take.
     */
    private void applyAge(int tick, IEntity entity)
    {
        KeyframeSegment<Integer> segment = this.age.findSegment(tick);

        entity.setAge(segment == null ? tick : segment.a.getValue() + tick - (int) segment.a.getTick());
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
            this.swing.interpolate(tick, 0F), this.sleepYaw.interpolate(tick, 0F));
    }

    private <T> void insert(KeyframeChannel<T> channel, int tick, T value, boolean changedOnly)
    {
        if (changedOnly)
        {
            Keyframe<T> previous = channel.findAtOrBefore(tick);

            if (previous != null && previous.getTick() < tick && channel.getFactory().compare(previous.getValue(), value))
            {
                return;
            }
        }

        int index = channel.insert(tick, value);

        /* Discrete state must never blend into an unrelated pose or flag bitset. */
        channel.getKeyframes().get(index).getInterpolation().setInterp(Interpolations.CONST);
    }
}
