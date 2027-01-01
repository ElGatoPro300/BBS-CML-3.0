package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.platform.Swings;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Editable discrete action channels; empty channels preserve legacy animation inputs. */
public final class PlayerActionChannels
{
    public static final List<String> POSES = List.of("dying", "sleeping", "elytra", "swimming", "crawling");
    public static final List<String> ITEMS = List.of("eat", "drink", "block", "bow", "crossbow", "spear", "spyglass", "toot_horn", "brush", "bundle", "spear_charge");
    public static final List<String> USE_ACTIONS = List.of("EAT", "DRINK", "BLOCK", "BOW", "CROSSBOW", "TRIDENT", "SPYGLASS", "TOOT_HORN", "BRUSH", "BUNDLE", "SPEAR");
    public static final List<String> SWINGS = List.of("swing_none", "swing_whack", "swing_stab");
    private static final List<String> SWING_TYPES = List.of("NONE", "WHACK", "STAB");
    private static final String SPEAR_CHARGE = "spear_charge";
    public static final List<String> FLAGS = List.of("riding", "creative_flying", "riptide", "left_handed", "using_offhand", "swinging_offhand", "touching_water", "crossbow_hold");
    private static final List<Integer> MASKS = List.of(PlayerAnimationState.RIDING, PlayerAnimationState.CREATIVE_FLYING,
        PlayerAnimationState.RIPTIDE, PlayerAnimationState.LEFT_HANDED, PlayerAnimationState.USING_OFFHAND,
        PlayerAnimationState.SWINGING_OFFHAND, PlayerAnimationState.TOUCHING_WATER, PlayerAnimationState.CROSSBOW_HOLD);

    private final Map<String, KeyframeChannel<Double>> channels = new LinkedHashMap<>();

    public PlayerActionChannels()
    {
        for (List<String> names : List.of(POSES, ITEMS, FLAGS, SWINGS, List.of("attack")))
        {
            for (String name : names)
            {
                this.channels.put(name, new KeyframeChannel<>("action_" + name, KeyframeFactories.DOUBLE));
            }
        }
    }

    public List<KeyframeChannel<Double>> getChannels()
    {
        return List.copyOf(this.channels.values());
    }

    public void record(int tick, PlayerAnimationState state, String useAction, boolean crossbowHold)
    {
        this.record(tick, state, useAction, crossbowHold, false);
    }

    public void record(int tick, PlayerAnimationState state, String useAction, boolean crossbowHold, boolean changedOnly)
    {
        String pose = state.isDead() ? "dying" : state.isSleeping() ? "sleeping" : state.isFlying() ? "elytra"
            : state.isSwimming() ? (state.has(PlayerAnimationState.TOUCHING_WATER) ? "swimming" : "crawling") : "";

        for (String name : POSES)
        {
            this.insert(name, tick, name.equals(pose), changedOnly);
        }

        for (int i = 0; i < ITEMS.size(); i++)
        {
            if (!Swings.EXIST && ITEMS.get(i).equals(SPEAR_CHARGE))
            {
                continue;
            }

            this.insert(ITEMS.get(i), tick, state.has(PlayerAnimationState.USING_ITEM) && USE_ACTIONS.get(i).equals(useAction), changedOnly);
        }

        for (int i = 0; i < FLAGS.size(); i++)
        {
            this.insert(FLAGS.get(i), tick, i == FLAGS.size() - 1 ? crossbowHold : state.has(MASKS.get(i)), changedOnly);
        }

        if (!state.swingType().isEmpty())
        {
            for (int i = 0; i < SWINGS.size(); i++)
            {
                this.insert(SWINGS.get(i), tick, SWING_TYPES.get(i).equals(state.swingType()), changedOnly);
            }
        }

        this.insert("attack", tick, state.swingProgress() > 0F, changedOnly);
    }

    public PlayerAnimationState apply(int tick, PlayerAnimationState state, boolean sneaking)
    {
        int flags = state.flags();
        String pose = state.pose();
        String item = state.useAction();
        String activePose = this.active(POSES, tick);
        String activeItem = this.active(ITEMS, tick);
        boolean poseTracks = POSES.stream().anyMatch(name -> !this.channels.get(name).isEmpty());
        boolean itemTracks = ITEMS.stream().anyMatch(name -> !this.channels.get(name).isEmpty());

        if (poseTracks)
        {
            pose = switch (activePose)
            {
                case "dying" -> "DYING";
                case "sleeping" -> "SLEEPING";
                case "elytra" -> "FALL_FLYING";
                case "swimming", "crawling" -> "SWIMMING";
                default -> sneaking ? "CROUCHING" : "STANDING";
            };
            flags = this.flag(flags, PlayerAnimationState.TOUCHING_WATER, activePose.equals("swimming"));
        }
        else if (pose.equals("CROUCHING") || pose.equals("STANDING"))
        {
            pose = sneaking ? "CROUCHING" : "STANDING";
        }

        if (itemTracks)
        {
            flags = this.flag(flags, PlayerAnimationState.USING_ITEM, !activeItem.isEmpty());
            item = activeItem.isEmpty() ? "NONE" : USE_ACTIONS.get(ITEMS.indexOf(activeItem));
        }

        for (int i = 0; i < FLAGS.size(); i++)
        {
            if (!this.channels.get(FLAGS.get(i)).isEmpty())
            {
                flags = this.flag(flags, MASKS.get(i), this.enabled(FLAGS.get(i), tick));
            }
        }

        if (state.pose().equals("SPIN_ATTACK") && !this.channels.get("riptide").isEmpty())
        {
            pose = this.enabled("riptide", tick) ? "SPIN_ATTACK" : sneaking ? "CROUCHING" : "STANDING";
        }

        if (activePose.equals("swimming") || activePose.equals("crawling"))
        {
            flags = this.flag(flags, PlayerAnimationState.TOUCHING_WATER, activePose.equals("swimming"));
        }

        int useTicks = (flags & PlayerAnimationState.USING_ITEM) == 0 ? 0 : state.useTicks();

        if (useTicks == 0 && !activeItem.isEmpty())
        {
            useTicks = this.elapsed(activeItem, tick);
        }

        boolean swimming = pose.equals("SWIMMING");
        boolean flying = pose.equals("FALL_FLYING");
        boolean dead = pose.equals("DYING");
        float swing = state.swingProgress();
        int swingDuration = Math.max(1, state.swingDuration());
        String activeSwing = this.active(SWINGS, tick);
        String swingType = activeSwing.isEmpty() ? state.swingType() : SWING_TYPES.get(SWINGS.indexOf(activeSwing));

        if (!this.channels.get("attack").isEmpty())
        {
            swing = !this.enabled("attack", tick) ? 0F : swing > 0F ? swing : (this.elapsed("attack", tick) % swingDuration) / (float) swingDuration;
        }

        return new PlayerAnimationState(pose, flags, useTicks,
            flying ? Math.max(1, state.flightTicks() == 0 ? this.elapsed("elytra", tick) : state.flightTicks()) : 0,
            dead ? Math.max(1, state.deathTicks() == 0 ? this.elapsed("dying", tick) : state.deathTicks()) : 0,
            swimming ? (state.isSwimming() ? state.leaningPitch() : 1F) : state.isSwimming() ? 0F : state.leaningPitch(), swing, state.sleepYaw(), item, swingType, swingDuration);
    }

    private int flag(int flags, int mask, boolean enabled)
    {
        return enabled ? flags | mask : flags & ~mask;
    }

    private String active(List<String> names, int tick)
    {
        for (String name : names)
        {
            if (this.enabled(name, tick))
            {
                return name;
            }
        }

        return "";
    }

    private boolean enabled(String name, int tick)
    {
        return this.channels.get(name).interpolate(tick, 0D) >= 0.5D;
    }

    private int elapsed(String name, int tick)
    {
        float start = tick;

        for (Keyframe<Double> frame : this.channels.get(name).getKeyframes())
        {
            if (frame.getTick() > tick)
            {
                break;
            }

            if (frame.getValue() < 0.5D)
            {
                start = -1F;
            }
            else if (start < 0F || start == tick)
            {
                start = frame.getTick();
            }
        }

        return Math.max(1, tick - (int) start + 1);
    }

    private void insert(String name, int tick, boolean enabled, boolean changedOnly)
    {
        KeyframeChannel<Double> channel = this.channels.get(name);
        Keyframe<Double> previous = changedOnly ? channel.findAtOrBefore(tick) : null;

        /* Constant keyframes: the state holds until the next one, so the same state again says nothing */
        if (previous != null && previous.getTick() < tick && previous.getValue() == (enabled ? 1D : 0D))
        {
            return;
        }

        int index = channel.insert(tick, enabled ? 1D : 0D);

        channel.getKeyframes().get(index).getInterpolation().setInterp(Interpolations.CONST);
    }
}
