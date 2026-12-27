package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.api.replays.ReplayTrack;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.runtime.HandBobbingTimeline;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueOpaque;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import org.joml.Vector2d;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ReplayKeyframes extends ValueGroup
{
    public static final String GROUP_POSITION = "position";
    public static final String GROUP_ROTATION = "rotation";
    public static final String GROUP_LEFT_STICK = "lstick";
    public static final String GROUP_RIGHT_STICK = "rstick";
    public static final String GROUP_TRIGGERS = "triggers";
    public static final String GROUP_EXTRA1 = "extra1";
    public static final String GROUP_EXTRA2 = "extra2";
    public static final String GROUP_ACTIONS = "actions";
    public static final String AGE_OFFSET = "age_offset";
    public static final String ANIMATION_SPEED = "animation_speed";
    /** The track older films wrote on every tick with the age of the player. */
    private static final String RECORDED_AGE = "player_age";

    public static final List<String> CURATED_CHANNELS = Arrays.asList("x", "y", "z", "pitch", "yaw", "headYaw", "bodyYaw", "sneaking", "sprinting", "item_main_hand", "item_off_hand", "item_head", "item_chest", "item_legs", "item_feet", "selected_slot", AGE_OFFSET, ANIMATION_SPEED, "stick_lx", "stick_ly", "stick_rx", "stick_ry", "trigger_l", "trigger_r", "extra1_x", "extra1_y", "extra2_x", "extra2_y", "grounded", "damage", "vX", "vY", "vZ");
    public static final List<String> ACTION_CHANNELS = actionChannelIds();


    public final KeyframeChannel<Double> x = new KeyframeChannel<>("x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> y = new KeyframeChannel<>("y", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> z = new KeyframeChannel<>("z", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<Double> vX = new KeyframeChannel<>("vX", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> vY = new KeyframeChannel<>("vY", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> vZ = new KeyframeChannel<>("vZ", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<Double> yaw = new KeyframeChannel<>("yaw", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> pitch = new KeyframeChannel<>("pitch", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> headYaw = new KeyframeChannel<>("headYaw", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> bodyYaw = new KeyframeChannel<>("bodyYaw", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<Double> sneaking = new KeyframeChannel<>("sneaking", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> sprinting = new KeyframeChannel<>("sprinting", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> grounded = new KeyframeChannel<>("grounded", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> fall = new KeyframeChannel<>("fall", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> damage = new KeyframeChannel<>("damage", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<Double> stickLeftX = new KeyframeChannel<>("stick_lx", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> stickLeftY = new KeyframeChannel<>("stick_ly", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> stickRightX = new KeyframeChannel<>("stick_rx", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> stickRightY = new KeyframeChannel<>("stick_ry", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> triggerLeft = new KeyframeChannel<>("trigger_l", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> triggerRight = new KeyframeChannel<>("trigger_r", KeyframeFactories.DOUBLE);

    /* Miscellaneous animatable keyframe channels */
    public final KeyframeChannel<Double> extra1X = new KeyframeChannel<>("extra1_x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> extra1Y = new KeyframeChannel<>("extra1_y", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> extra2X = new KeyframeChannel<>("extra2_x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> extra2Y = new KeyframeChannel<>("extra2_y", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<ItemStack> mainHand = new KeyframeChannel<>("item_main_hand", KeyframeFactories.ITEM_STACK);
    public final KeyframeChannel<ItemStack> offHand = new KeyframeChannel<>("item_off_hand", KeyframeFactories.ITEM_STACK);
    public final KeyframeChannel<ItemStack> armorHead = new KeyframeChannel<>("item_head", KeyframeFactories.ITEM_STACK);
    public final KeyframeChannel<ItemStack> armorChest = new KeyframeChannel<>("item_chest", KeyframeFactories.ITEM_STACK);
    public final KeyframeChannel<ItemStack> armorLegs = new KeyframeChannel<>("item_legs", KeyframeFactories.ITEM_STACK);
    public final KeyframeChannel<ItemStack> armorFeet = new KeyframeChannel<>("item_feet", KeyframeFactories.ITEM_STACK);
    public final KeyframeChannel<Integer> selectedSlot = new KeyframeChannel<>("selected_slot", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Float> shadowSize = new KeyframeChannel<>("shadow_size", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> shadowOpacity = new KeyframeChannel<>("shadow_opacity", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> shadowSizeZ = new KeyframeChannel<>("shadow_size_z", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> shadowOffsetX = new KeyframeChannel<>("shadow_offset_x", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> shadowOffsetY = new KeyframeChannel<>("shadow_offset_y", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> shadowOffsetZ = new KeyframeChannel<>("shadow_offset_z", KeyframeFactories.FLOAT);
    /** What is added to the tick to get the age of the entity, the clock of its procedural animations. */
    public final KeyframeChannel<Integer> ageOffset = new KeyframeChannel<>(AGE_OFFSET, KeyframeFactories.INTEGER);
    /** How fast the clock of the procedural animations runs; 1 without keyframes. */
    public final KeyframeChannel<Float> animationSpeed = new KeyframeChannel<>(ANIMATION_SPEED, KeyframeFactories.FLOAT);
    private final PlayerAnimationChannels playerAnimation = new PlayerAnimationChannels();

    private static List<String> actionChannelIds()
    {
        List<String> ids = new ArrayList<>(List.of("sneaking", "sprinting", "grounded", "fall", "damage"));

        for (KeyframeChannel<Double> channel : new PlayerActionChannels().getChannels())
        {
            ids.add(channel.getId());
        }

        ids.addAll(List.of("player_use_ticks", "player_flight_ticks", "player_death_ticks", "player_lean", "player_swing", "player_swing_duration", "player_sleep_yaw"));

        return List.copyOf(ids);
    }

    public ReplayKeyframes(String id)
    {
        super(id);

        this.add(this.x);
        this.add(this.y);
        this.add(this.z);
        this.add(this.vX);
        this.add(this.vY);
        this.add(this.vZ);
        this.add(this.yaw);
        this.add(this.pitch);
        this.add(this.headYaw);
        this.add(this.bodyYaw);
        this.add(this.sneaking);
        this.add(this.sprinting);
        this.add(this.grounded);
        this.add(this.fall);
        this.add(this.damage);
        this.add(this.stickLeftX);
        this.add(this.stickLeftY);
        this.add(this.stickRightX);
        this.add(this.stickRightY);
        this.add(this.triggerLeft);
        this.add(this.triggerRight);
        this.add(this.extra1X);
        this.add(this.extra1Y);
        this.add(this.extra2X);
        this.add(this.extra2Y);

        this.add(this.mainHand);
        this.add(this.offHand);
        this.add(this.armorHead);
        this.add(this.armorChest);
        this.add(this.armorLegs);
        this.add(this.armorFeet);
        this.add(this.selectedSlot);
        this.add(this.shadowSize);
        this.add(this.shadowOpacity);
        this.add(this.shadowSizeZ);
        this.add(this.shadowOffsetX);
        this.add(this.shadowOffsetY);
        this.add(this.shadowOffsetZ);
        this.add(this.ageOffset);
        this.add(this.animationSpeed);

        BBSMod.getReplayTracks().attach(this);

        for (KeyframeChannel<?> channel : this.playerAnimation.getChannels())
        {
            this.add(channel);
        }
    }

    @Override
    public void fromData(BaseType data)
    {
        for (BaseValue value : this.getAll())
        {
            if (value instanceof ValueOpaque)
            {
                this.remove(value);
            }
        }

        BBSMod.getReplayTracks().attach(this);

        if (data.isMap())
        {
            for (String key : data.asMap().keys())
            {
                BaseType saved = data.asMap().get(key);
                boolean unavailable = saved.isMap()
                    && !KeyframeFactories.FACTORIES.containsKey(saved.asMap().getString("type"));

                if (key.contains(":") && (this.get(key) == null || unavailable))
                {
                    this.add(new ValueOpaque(key, saved));
                }
            }
        }

        super.fromData(data);

        if (data.isMap())
        {
            this.migrateRecordedAge(data.asMap());
        }
    }

    /** One keyframe at the start keeps the phase that the recorded age of an older film gave to the animations. */
    private void migrateRecordedAge(MapType data)
    {
        if (data.has(AGE_OFFSET) || !data.has(RECORDED_AGE))
        {
            return;
        }

        KeyframeChannel<Integer> recorded = new KeyframeChannel<>(RECORDED_AGE, KeyframeFactories.INTEGER);

        recorded.fromData(data.get(RECORDED_AGE));

        if (!recorded.isEmpty())
        {
            Keyframe<Integer> first = recorded.getKeyframes().get(0);

            this.ageOffset.insert(0F, first.getValue() - (int) first.getTick());
        }
    }

    /** @return the age of the entity at a tick of the replay */
    public int getAge(int tick)
    {
        return tick + this.ageOffset.interpolate(tick, 0);
    }

    /** @return the speed of the animations at a tick of the replay */
    public float getAnimationSpeed(int tick)
    {
        return this.animationSpeed.interpolate(tick, 1F);
    }

    /**
     * Puts the clock of the animations of a stand-in where the speed track has it once the entity is updated at a tick.
     * The clock adds up the speed of every tick before, so a change of speed never makes the animation jump.
     */
    public void applyAnimationClock(int tick, IEntity entity)
    {
        if (entity instanceof StubEntity stub)
        {
            int age = tick + 1;

            stub.setAnimationClock((float) (this.getElapsedAnimation(age) - age), this.getAnimationSpeed(age));
        }
    }

    /** The speeds of the ticks before one added up; outside its keyframes the speed does not change. */
    private double getElapsedAnimation(int ticks)
    {
        List<Keyframe<Float>> keyframes = this.animationSpeed.getKeyframes();

        if (keyframes.isEmpty() || ticks <= 0)
        {
            return ticks;
        }

        Keyframe<Float> last = keyframes.get(keyframes.size() - 1);
        int from = Math.max(0, Math.min(ticks, (int) Math.floor(keyframes.get(0).getTick())));
        int to = Math.max(from, Math.min(ticks, (int) Math.ceil(last.getTick())));
        double elapsed = (double) from * keyframes.get(0).getValue() + (double) (ticks - to) * last.getValue();

        for (int i = from; i < to; i++)
        {
            elapsed += this.getAnimationSpeed(i);
        }

        return elapsed;
    }

    public List<KeyframeChannel<?>> getChannels()
    {
        ArrayList<KeyframeChannel<?>> channels = new ArrayList<>();

        for (BaseValue baseValue : this.getAll())
        {
            if (baseValue instanceof KeyframeChannel<?> channel)
            {
                channels.add(channel);
            }
        }

        return channels;
    }

    public void shift(float tick)
    {
        for (KeyframeChannel<?> channel : this.getChannels())
        {
            for (Keyframe<?> keyframe : channel.getKeyframes())
            {
                keyframe.setTick(keyframe.getTick() + tick);
            }
        }
    }

    public void copyOver(ReplayKeyframes keyframes, int tick)
    {
        for (KeyframeChannel<?> channel : this.getChannels())
        {
            BaseValue keyframe = keyframes.get(channel.getId());

            /* A take does not move the phase of the animations of a replay that already has one */
            if (channel == this.ageOffset && !channel.isEmpty())
            {
                continue;
            }

            if (keyframe instanceof KeyframeChannel<?> keyframeChannel)
            {
                channel.copyOver(keyframeChannel, tick);
            }
        }
    }

    public void record(int tick, IEntity entity, List<String> groups)
    {
        this.record(tick, entity, groups, false);
    }

    /**
     * Same as {@link #record(int, IEntity, List)}, writing a keyframe only where a value changes (see
     * {@link KeyframeChannel#insertIfChanged}). For what is recorded from scratch, like the mobs of a take, which
     * would otherwise grow a keyframe per channel per tick even when they stand still. A take over a timeline that
     * already has keyframes is not recorded this way: the cut of the take (bridge and seal) counts on them.
     */
    public void recordChanged(int tick, IEntity entity, List<String> groups)
    {
        this.record(tick, entity, groups, true);
    }

    private void record(int tick, IEntity entity, List<String> groups, boolean changedOnly)
    {
        BBSMod.getReplayTracks().record(this, tick, entity, groups);

        /* The start of a take keeps the phase of the real entity; a stand-in has none of its own */
        if (entity instanceof MCEntity && this.ageOffset.isEmpty())
        {
            this.ageOffset.insert(tick, entity.getAge() - tick);
        }

        boolean empty = groups == null || groups.isEmpty();
        boolean position = empty || groups.contains(GROUP_POSITION);
        boolean rotation = empty || groups.contains(GROUP_ROTATION);
        boolean leftStick = empty || groups.contains(GROUP_LEFT_STICK);
        boolean rightStick = empty || groups.contains(GROUP_RIGHT_STICK);
        boolean triggers = empty || groups.contains(GROUP_TRIGGERS);
        boolean extra1 = empty || groups.contains(GROUP_EXTRA1);
        boolean extra2 = empty || groups.contains(GROUP_EXTRA2);

        /* Position and rotation */
        if (position)
        {
            this.put(this.x, tick, entity.getX(), changedOnly);
            this.put(this.y, tick, entity.getY(), changedOnly);
            this.put(this.z, tick, entity.getZ(), changedOnly);

            this.put(this.vX, tick, entity.getVelocity().x, changedOnly);
            this.put(this.vY, tick, entity.getVelocity().y, changedOnly);
            this.put(this.vZ, tick, entity.getVelocity().z, changedOnly);

            this.put(this.fall, tick, (double) entity.getFallDistance(), changedOnly);
        }

        this.put(this.sneaking, tick, entity.isSneaking() ? 1D : 0D, changedOnly);
        this.put(this.sprinting, tick, entity.isSprinting() ? 1D : 0D, changedOnly);
        this.put(this.grounded, tick, entity.isOnGround() ? 1D : 0D, changedOnly);
        this.put(this.damage, tick, (double) entity.getHurtTimer(), changedOnly);

        if (rotation)
        {
            this.put(this.yaw, tick, (double) entity.getYaw(), changedOnly);
            this.put(this.pitch, tick, (double) entity.getPitch(), changedOnly);
            this.put(this.headYaw, tick, (double) entity.getHeadYaw(), changedOnly);
            this.put(this.bodyYaw, tick, (double) entity.getBodyYaw(), changedOnly);
        }

        float[] sticks = entity.getExtraVariables();

        if (leftStick)
        {
            this.put(this.stickLeftX, tick, (double) sticks[0], changedOnly);
            this.put(this.stickLeftY, tick, (double) sticks[1], changedOnly);
        }

        if (rightStick)
        {
            this.put(this.stickRightX, tick, (double) sticks[2], changedOnly);
            this.put(this.stickRightY, tick, (double) sticks[3], changedOnly);
        }

        if (triggers)
        {
            this.put(this.triggerLeft, tick, (double) sticks[4], changedOnly);
            this.put(this.triggerRight, tick, (double) sticks[5], changedOnly);
        }

        if (extra1)
        {
            this.put(this.extra1X, tick, (double) sticks[6], changedOnly);
            this.put(this.extra1Y, tick, (double) sticks[7], changedOnly);
        }

        if (extra2)
        {
            this.put(this.extra2X, tick, (double) sticks[8], changedOnly);
            this.put(this.extra2Y, tick, (double) sticks[9], changedOnly);
        }

        if (empty || groups.contains(GROUP_ACTIONS))
        {
            this.playerAnimation.record(tick, entity, changedOnly);
        }

        if (empty)
        {
            this.mainHand.insert(tick, entity.getEquipmentStack(EquipmentSlot.MAINHAND).copy());
            this.offHand.insert(tick, entity.getEquipmentStack(EquipmentSlot.OFFHAND).copy());
            this.armorHead.insert(tick, entity.getEquipmentStack(EquipmentSlot.HEAD).copy());
            this.armorChest.insert(tick, entity.getEquipmentStack(EquipmentSlot.CHEST).copy());
            this.armorLegs.insert(tick, entity.getEquipmentStack(EquipmentSlot.LEGS).copy());
            this.armorFeet.insert(tick, entity.getEquipmentStack(EquipmentSlot.FEET).copy());
            this.selectedSlot.insert(tick, entity.getSelectedSlot());
        }
    }

    private <T> void put(KeyframeChannel<T> channel, int tick, T value, boolean changedOnly)
    {
        if (changedOnly)
        {
            channel.insertLinear(tick, value);
        }
        else
        {
            channel.insert(tick, value);
        }
    }

    /**
     * Remove keyframes at {@code tick} and later from the channels that
     * {@link #record} writes for the given groups, so a new take does not lerp
     * into the poses left over from a previous one.
     */
    public void clearFrom(float tick, List<String> groups)
    {
        boolean empty = groups == null || groups.isEmpty();

        if (empty || groups.contains(GROUP_POSITION))
        {
            for (KeyframeChannel<Double> channel : Arrays.asList(this.x, this.y, this.z, this.vX, this.vY, this.vZ, this.fall))
            {
                channel.removeFrom(tick);
            }
        }

        for (KeyframeChannel<Double> channel : this.getPoseChannels())
        {
            channel.removeFrom(tick);
        }

        if (empty || groups.contains(GROUP_ROTATION))
        {
            for (KeyframeChannel<Double> channel : this.getRotationChannels())
            {
                channel.removeFrom(tick);
            }
        }

        for (KeyframeChannel<Double> channel : this.getStickChannels(groups))
        {
            channel.removeFrom(tick);
        }

        if (empty || groups.contains(GROUP_ACTIONS))
        {
            for (KeyframeChannel<?> channel : this.playerAnimation.getChannels())
            {
                channel.removeFrom(tick);
            }
        }

        for (ReplayTrack<?> track : BBSMod.getReplayTracks().definitions())
        {
            if ((empty || groups.contains(track.recordingGroup())) && this.get(track.id()) instanceof KeyframeChannel<?> channel)
            {
                channel.removeFrom(tick);
            }
        }

        if (empty)
        {
            for (KeyframeChannel<ItemStack> channel : Arrays.asList(this.mainHand, this.offHand, this.armorHead, this.armorChest, this.armorLegs, this.armorFeet))
            {
                channel.removeFrom(tick);
            }

            this.selectedSlot.removeFrom(tick);
        }
    }

    /**
     * Resume-capture bridge: freeze the pose already on the timeline at {@code tick},
     * then clear from that tick. Empty channels are left alone, because seeding
     * defaults (0 degrees faces south) would make a from-scratch take face south
     * until the first real insert. Position is only cleared; the hard cut is sealed
     * after the take with {@link #sealPositionRecordingCut}.
     */
    public void bridgeRecordingFrom(float tick, List<String> groups)
    {
        boolean empty = groups == null || groups.isEmpty();
        List<KeyframeChannel<Double>> rotation = empty || groups.contains(GROUP_ROTATION) ? this.getRotationChannels() : new ArrayList<>();
        List<KeyframeChannel<Double>> idle = new ArrayList<>(this.getPoseChannels());

        idle.addAll(this.getStickChannels(groups));

        List<Double> rotationValues = new ArrayList<>();
        List<Double> idleValues = new ArrayList<>();
        List<ItemStack> items = new ArrayList<>();
        List<KeyframeChannel<ItemStack>> itemChannels = Arrays.asList(this.mainHand, this.offHand, this.armorHead, this.armorChest, this.armorLegs, this.armorFeet);

        for (KeyframeChannel<Double> channel : rotation)
        {
            rotationValues.add(this.snapshot(channel, tick));
        }

        for (KeyframeChannel<Double> channel : idle)
        {
            idleValues.add(this.snapshot(channel, tick));
        }

        for (KeyframeChannel<ItemStack> channel : itemChannels)
        {
            items.add(empty ? this.snapshot(channel, tick) : null);
        }

        Integer slot = empty ? this.snapshot(this.selectedSlot, tick) : null;

        this.clearFrom(tick, groups);

        for (int i = 0; i < rotation.size(); i++)
        {
            if (rotationValues.get(i) != null)
            {
                rotation.get(i).insert(tick, rotationValues.get(i));
            }
        }

        for (int i = 0; i < idle.size(); i++)
        {
            this.restoreIdleDouble(idle.get(i), tick, idleValues.get(i));
        }

        for (int i = 0; i < itemChannels.size(); i++)
        {
            if (items.get(i) != null)
            {
                itemChannels.get(i).insert(tick, items.get(i));
            }
        }

        if (slot != null)
        {
            this.selectedSlot.insert(tick, slot);
        }
    }

    /**
     * After a re-record, insert position hold keyframes one tick before the first
     * new keyframe when it differs from the timeline before the take. Run it after
     * {@link KeyframeChannel#simplify()}, so the hold is not stripped as redundant.
     */
    public void sealPositionRecordingCut(float fromTick, BaseType beforeRecording, List<String> groups)
    {
        boolean empty = groups == null || groups.isEmpty();

        if ((!empty && !groups.contains(GROUP_POSITION)) || beforeRecording == null || fromTick < 1F)
        {
            return;
        }

        ReplayKeyframes before = new ReplayKeyframes("recording_cut_before");

        before.fromData(beforeRecording);

        this.sealPositionChannelCut(this.x, before.x, fromTick);
        this.sealPositionChannelCut(this.y, before.y, fromTick);
        this.sealPositionChannelCut(this.z, before.z, fromTick);
        this.sealPositionChannelCut(this.vX, before.vX, fromTick);
        this.sealPositionChannelCut(this.vY, before.vY, fromTick);
        this.sealPositionChannelCut(this.vZ, before.vZ, fromTick);
        this.sealPositionChannelCut(this.fall, before.fall, fromTick);
    }

    private void sealPositionChannelCut(KeyframeChannel<Double> channel, KeyframeChannel<Double> before, float fromTick)
    {
        if (channel.isEmpty() || before.isEmpty())
        {
            return;
        }

        Keyframe<Double> firstNew = null;

        for (Keyframe<Double> keyframe : channel.getKeyframes())
        {
            if (keyframe.getTick() >= fromTick)
            {
                firstNew = keyframe;

                break;
            }
        }

        float holdTick = firstNew == null ? -1F : firstNew.getTick() - 1F;

        if (holdTick < 0F)
        {
            return;
        }

        Double oldValue = before.interpolate(holdTick);

        if (oldValue != null && !channel.getFactory().compare(oldValue, firstNew.getValue()))
        {
            channel.insert(holdTick, channel.getFactory().copy(oldValue));
        }
    }

    /** The tracks a position and rotation insert writes. */
    public List<KeyframeChannel<Double>> getTransformChannels()
    {
        List<KeyframeChannel<Double>> channels = new ArrayList<>(Arrays.asList(this.x, this.y, this.z, this.vX, this.vY, this.vZ, this.fall));

        channels.addAll(this.getPoseChannels());
        channels.addAll(this.getRotationChannels());

        return channels;
    }

    /** Keys the transform tracks with the value each already has at the tick; the empty ones are left alone. */
    public void insertInterpolated(float tick)
    {
        for (KeyframeChannel<Double> channel : this.getTransformChannels())
        {
            KeyframeSegment<Double> segment = channel.find(tick);

            if (segment == null)
            {
                continue;
            }

            Keyframe<Double> inserted = channel.get(channel.insert(tick, segment.createInterpolated()));

            if (segment.a != inserted)
            {
                inserted.copyOverExtra(segment.a);
            }
        }
    }

    /**
     * Sneaking, sprinting, grounded and damage are written by every take
     */
    private List<KeyframeChannel<Double>> getPoseChannels()
    {
        return Arrays.asList(this.sneaking, this.sprinting, this.grounded, this.damage);
    }

    private List<KeyframeChannel<Double>> getRotationChannels()
    {
        return Arrays.asList(this.yaw, this.pitch, this.headYaw, this.bodyYaw);
    }

    private List<KeyframeChannel<Double>> getStickChannels(List<String> groups)
    {
        boolean empty = groups == null || groups.isEmpty();
        List<KeyframeChannel<Double>> channels = new ArrayList<>();

        if (empty || groups.contains(GROUP_LEFT_STICK))
        {
            channels.addAll(Arrays.asList(this.stickLeftX, this.stickLeftY));
        }

        if (empty || groups.contains(GROUP_RIGHT_STICK))
        {
            channels.addAll(Arrays.asList(this.stickRightX, this.stickRightY));
        }

        if (empty || groups.contains(GROUP_TRIGGERS))
        {
            channels.addAll(Arrays.asList(this.triggerLeft, this.triggerRight));
        }

        if (empty || groups.contains(GROUP_EXTRA1))
        {
            channels.addAll(Arrays.asList(this.extra1X, this.extra1Y));
        }

        if (empty || groups.contains(GROUP_EXTRA2))
        {
            channels.addAll(Arrays.asList(this.extra2X, this.extra2Y));
        }

        return channels;
    }

    private <T> T snapshot(KeyframeChannel<T> channel, float tick)
    {
        if (channel.isEmpty())
        {
            return null;
        }

        T value = channel.interpolate(tick);

        return value == null ? null : channel.getFactory().copy(value);
    }

    /**
     * Bridge-restore for idle-prone doubles after {@link #clearFrom}. A non-zero value
     * is always restored; a zero is restored only when a previous keyframe holds a
     * different value that has to be cut at {@code tick}. Otherwise films with a sole
     * zero at tick 0 would re-seed these channels on every re-record
     */
    private void restoreIdleDouble(KeyframeChannel<Double> channel, float tick, Double value)
    {
        if (value == null)
        {
            return;
        }

        if (value == 0D)
        {
            Keyframe<Double> previous = null;

            for (Keyframe<Double> frame : channel.getKeyframes())
            {
                if (frame.getTick() >= tick)
                {
                    break;
                }

                previous = frame;
            }

            if (previous == null || previous.getValue() == null || previous.getValue() == 0D)
            {
                return;
            }
        }

        channel.insert(tick, value);
    }

    public void apply(int tick, IEntity entity)
    {
        this.apply(tick, entity, null);
    }

    /**
     * The time each channel of the movement is read at: the tick itself, or a stepped one when a modifier steps the channel. The
     * previous value of a channel is the one of the previous step, so the animation that follows the movement (the walk) sees the
     * jump of each step; the render pins the previous value to the current one for the draw only (see StepFilmHold).
     */
    public interface ChannelTime
    {
        public static final ChannelTime NONE = new ChannelTime()
        {
            @Override
            public float of(String channelId, float tick)
            {
                return tick;
            }

            @Override
            public boolean steps(String channelId, float tick)
            {
                return false;
            }
        };

        public float of(String channelId, float tick);

        public boolean steps(String channelId, float tick);
    }

    /**
     * Apply a frame at given tick on the given entity.
     */
    public void apply(int tick, IEntity entity, List<String> groups)
    {
        this.apply(tick, entity, groups, ChannelTime.NONE);
    }

    /**
     * Apply a frame at given tick on the given entity, reading each channel of the movement at the time {@code time} says.
     */
    public void apply(int tick, IEntity entity, List<String> groups, ChannelTime time)
    {
        boolean empty = groups == null || groups.isEmpty();
        boolean position = empty || !groups.contains(GROUP_POSITION);
        boolean rotation = empty || !groups.contains(GROUP_ROTATION);
        boolean leftStick = empty || !groups.contains(GROUP_LEFT_STICK);
        boolean rightStick = empty || !groups.contains(GROUP_RIGHT_STICK);
        boolean triggers = empty || !groups.contains(GROUP_TRIGGERS);
        boolean extra1 = empty || !groups.contains(GROUP_EXTRA1);
        boolean extra2 = empty || !groups.contains(GROUP_EXTRA2);

        if (position)
        {
            this.applyPosition(tick, entity, time);
        }

        if (rotation)
        {
            this.applyRotation(tick, entity, time);
        }

        /* Motion and fall distance */
        entity.setSneaking(this.sneaking.interpolate(tick) != 0D);
        entity.setSprinting(this.sprinting.interpolate(tick) != 0D);
        entity.setOnGround(this.grounded.interpolate(tick) != 0D);
        entity.setHurtTimer(this.damage.interpolate(tick).intValue());

        float[] sticks = entity.getExtraVariables();

        if (leftStick)
        {
            sticks[0] = this.stickLeftX.interpolate(tick).floatValue();
            sticks[1] = this.stickLeftY.interpolate(tick).floatValue();
        }

        if (rightStick)
        {
            sticks[2] = this.stickRightX.interpolate(tick).floatValue();
            sticks[3] = this.stickRightY.interpolate(tick).floatValue();
        }

        if (triggers)
        {
            sticks[4] = this.triggerLeft.interpolate(tick).floatValue();
            sticks[5] = this.triggerRight.interpolate(tick).floatValue();
        }

        if (extra1)
        {
            sticks[6] = this.extra1X.interpolate(tick).floatValue();
            sticks[7] = this.extra1Y.interpolate(tick).floatValue();
        }

        if (extra2)
        {
            sticks[8] = this.extra2X.interpolate(tick).floatValue();
            sticks[9] = this.extra2Y.interpolate(tick).floatValue();
        }

        this.applyHeld(tick, entity);
        BBSMod.getReplayTracks().apply(this, tick, entity, groups);
    }

    /**
     * Applies what the entity holds and wears at a tick, and the animation state of those items (use, swing, pose): the part of a frame that
     * a Trail copy replays at its own time.
     */
    public void applyHeld(int tick, IEntity entity)
    {
        entity.setEquipmentStack(EquipmentSlot.MAINHAND, this.mainHand.interpolate(tick));
        entity.setEquipmentStack(EquipmentSlot.OFFHAND, this.offHand.interpolate(tick));
        entity.setEquipmentStack(EquipmentSlot.HEAD, this.armorHead.interpolate(tick));
        entity.setEquipmentStack(EquipmentSlot.CHEST, this.armorChest.interpolate(tick));
        entity.setEquipmentStack(EquipmentSlot.LEGS, this.armorLegs.interpolate(tick));
        entity.setEquipmentStack(EquipmentSlot.FEET, this.armorFeet.interpolate(tick));
        this.applyPlayerAnimation(tick, entity);
    }

    public void applyPlayerAnimation(int tick, IEntity entity)
    {
        this.playerAnimation.apply(tick, entity);
    }

    public HandBobbingTimeline.Frame getHandBobbing(int tick)
    {
        return this.playerAnimation.getHandBobbing(tick);
    }

    public void recordHandBobbing(int tick, float distance, float stride)
    {
        this.playerAnimation.recordHandBobbing(tick, distance, stride);
    }

    /** Places the entity where the replay is at the tick, without its actions, items and the rest of its channels. */
    public void applyMovement(int tick, IEntity entity, ChannelTime time)
    {
        this.applyPosition(tick, entity, time);
        this.applyRotation(tick, entity, time);
    }

    private void applyPosition(int tick, IEntity entity, ChannelTime time)
    {
        float tx = time.of("x", tick);
        float ty = time.of("y", tick);
        float tz = time.of("z", tick);

        entity.setVelocity(this.vX.interpolate(tx).floatValue(), this.vY.interpolate(ty).floatValue(), this.vZ.interpolate(tz).floatValue());
        entity.setPreviousVelocity(this.vX.interpolate(time.of("x", tick - 1)).floatValue(), this.vY.interpolate(time.of("y", tick - 1)).floatValue(), this.vZ.interpolate(time.of("z", tick - 1)).floatValue());
        entity.setFallDistance(this.fall.interpolate(tick).floatValue());

        KeyframeSegment<Double> x = this.x.findSegment(tx);
        Vector2d xx = this.getPrev(x, this.x.interpolate(time.of("x", tick - 1)), tx);
        KeyframeSegment<Double> y = this.y.findSegment(ty);
        Vector2d yy = this.getPrev(y, this.y.interpolate(time.of("y", tick - 1)), ty);
        KeyframeSegment<Double> z = this.z.findSegment(tz);
        Vector2d zz = this.getPrev(z, this.z.interpolate(time.of("z", tick - 1)), tz);

        entity.setPosition(xx.x, yy.x, zz.x);
        entity.setPrevX(xx.y);
        entity.setPrevY(yy.y);
        entity.setPrevZ(zz.y);
    }

    private void applyRotation(int tick, IEntity entity, ChannelTime time)
    {
        float tYaw = time.of("yaw", tick);
        float tPitch = time.of("pitch", tick);
        float tHead = time.of("headYaw", tick);
        float tBody = time.of("bodyYaw", tick);

        KeyframeSegment<Double> yaw = this.yaw.findSegment(tYaw);
        Vector2d yyaw = this.getPrev(yaw, this.yaw.interpolate(time.of("yaw", tick - 1)), tYaw);
        KeyframeSegment<Double> pitch = this.pitch.findSegment(tPitch);
        Vector2d ppitch = this.getPrev(pitch, this.pitch.interpolate(time.of("pitch", tick - 1)), tPitch);
        KeyframeSegment<Double> headYaw = this.headYaw.findSegment(tHead);
        Vector2d hheadYaw = this.getPrev(headYaw, this.headYaw.interpolate(time.of("headYaw", tick - 1)), tHead);
        KeyframeSegment<Double> bodyYaw = this.bodyYaw.findSegment(tBody);
        Vector2d bbodyYaw = this.getPrev(bodyYaw, this.bodyYaw.interpolate(time.of("bodyYaw", tick - 1)), tBody);

        entity.setYaw((float) yyaw.x);
        entity.setPitch((float) ppitch.x);
        entity.setHeadYaw((float) hheadYaw.x);
        entity.setBodyYaw((float) bbodyYaw.x);

        entity.setPrevYaw((float) yyaw.y);
        entity.setPrevPitch((float) ppitch.y);
        entity.setPrevHeadYaw((float) hheadYaw.y);
        entity.setPrevBodyYaw((float) bbodyYaw.y);
    }

    /**
     * Force teleportation for the previous keyframe being constant
     */
    private Vector2d getPrev(KeyframeSegment<Double> frame, double prev, float tick)
    {
        if (frame == null)
        {
            return new Vector2d(prev, prev);
        }

        IInterp interp = frame.a.getInterpolation().getInterp();
        Double interpolated = frame.createInterpolated();

        /* On the tick of a constant keyframe the value arrives through the segment before it. When that one is smooth the value is not a jump, so the
         * previous value stays the one of the tick before (pinning it to the keyframe makes the last step of the approach a teleport). A constant
         * keyframe holds its value from there on, and a constant one before the tick still gives the jump that follows its hold. */
        boolean arrival = frame.preA != frame.a && frame.a.getTick() == tick;
        boolean smoothArrival = arrival && !(frame.preA.getInterpolation().getInterp() == Interpolations.CONST || frame.preA.getInterpolation().getInterp() == Interpolations.STEP);

        if ((interp == Interpolations.CONST || interp == Interpolations.STEP) && !smoothArrival)
        {
            if (interpolated != null)
            {
                prev = interpolated;
            }

            return new Vector2d(prev, prev);
        }

        if (frame.preA != frame.a && frame.a.getTick() == tick && (frame.preA.getInterpolation().getInterp() == Interpolations.CONST || frame.preA.getInterpolation().getInterp() == Interpolations.STEP))
        {
            if (interpolated != null)
            {
                prev = interpolated;
            }

            return new Vector2d(prev, prev);
        }

        return new Vector2d(interpolated == null ? prev : interpolated, prev);
    }

    /** Whether any track of the shadow carries keyframes. */
    public boolean hasShadowKeyframes()
    {
        return !this.shadowSize.isEmpty() || !this.shadowSizeZ.isEmpty() || !this.shadowOpacity.isEmpty()
            || !this.shadowOffsetX.isEmpty() || !this.shadowOffsetY.isEmpty() || !this.shadowOffsetZ.isEmpty();
    }
}
