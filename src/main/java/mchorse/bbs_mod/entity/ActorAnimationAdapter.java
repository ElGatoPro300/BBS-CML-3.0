package mchorse.bbs_mod.entity;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.platform.Tags;

import net.minecraft.nbt.CompoundTag;

/** Transports replay animation snapshots through Minecraft's entity tracker. */
public final class ActorAnimationAdapter
{
    private ActorAnimationAdapter()
    {}

    public static void applyReplay(int tick, ReplayKeyframes keyframes, ActorEntity actor)
    {
        keyframes.applyPlayerAnimation(tick, actor.getEntity());
        BBSMod.getReplayTracks().apply(keyframes, tick, actor.getEntity(), null);
        actor.getEntity().setRecordedHurtTimer(keyframes.damage.interpolate(tick).intValue());
        actor.updateAnimationPose();
    }

    public static CompoundTag capture(MCEntity entity)
    {
        CompoundTag data = new CompoundTag();
        PlayerAnimationState current = entity.getRecordedPlayerAnimationState();

        data.putInt("hurt", entity.getHurtTimer());

        if (current != null)
        {
            PlayerAnimationState previous = entity.getPreviousPlayerAnimationState();

            data.put("current", encode(current));
            data.put("previous", encode(previous == null ? current : previous));
            data.putInt("age", entity.getAge());
        }

        return data;
    }

    public static void apply(CompoundTag data, MCEntity entity)
    {
        entity.setRecordedHurtTimer(Tags.getInt(data, "hurt"));

        if (!data.contains("current"))
        {
            entity.setPlayerAnimationState(null);

            return;
        }

        entity.setPlayerAnimationState(decode(Tags.getCompound(data, "previous")));
        entity.setPlayerAnimationState(decode(Tags.getCompound(data, "current")));
        entity.setAge(Tags.getInt(data, "age"));
    }

    private static CompoundTag encode(PlayerAnimationState state)
    {
        CompoundTag data = new CompoundTag();

        data.putString("pose", state.pose());
        data.putInt("flags", state.flags());
        data.putInt("use", state.useTicks());
        data.putInt("flight", state.flightTicks());
        data.putInt("death", state.deathTicks());
        data.putFloat("lean", state.leaningPitch());
        data.putFloat("swing", state.swingProgress());
        data.putFloat("sleep", state.sleepYaw());
        data.putString("action", state.useAction());

        if (!state.swingType().isEmpty())
        {
            data.putString("swing_type", state.swingType());
            data.putInt("swing_duration", state.swingDuration());
        }

        return data;
    }

    private static PlayerAnimationState decode(CompoundTag data)
    {
        return new PlayerAnimationState(Tags.getString(data, "pose"), Tags.getInt(data, "flags"), Tags.getInt(data, "use"),
            Tags.getInt(data, "flight"), Tags.getInt(data, "death"), Tags.getFloat(data, "lean"), Tags.getFloat(data, "swing"),
            Tags.getFloat(data, "sleep"), Tags.getString(data, "action"), Tags.getString(data, "swing_type"),
            data.contains("swing_duration") ? Math.max(1, Tags.getInt(data, "swing_duration")) : PlayerAnimationState.SWING_DURATION);
    }
}
