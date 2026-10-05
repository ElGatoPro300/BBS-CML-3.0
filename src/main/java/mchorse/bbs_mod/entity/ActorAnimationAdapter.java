package mchorse.bbs_mod.entity;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.entities.MCEntity;

import net.minecraft.nbt.NbtCompound;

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

    public static NbtCompound capture(MCEntity entity)
    {
        NbtCompound data = new NbtCompound();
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

    public static void apply(NbtCompound data, MCEntity entity)
    {
        entity.setRecordedHurtTimer(data.getInt("hurt"));

        if (!data.contains("current"))
        {
            entity.setPlayerAnimationState(null);

            return;
        }

        entity.setPlayerAnimationState(decode(data.getCompound("previous")));
        entity.setPlayerAnimationState(decode(data.getCompound("current")));
        entity.setAge(data.getInt("age"));
    }

    private static NbtCompound encode(PlayerAnimationState state)
    {
        NbtCompound data = new NbtCompound();

        data.putString("pose", state.pose());
        data.putInt("flags", state.flags());
        data.putInt("use", state.useTicks());
        data.putInt("flight", state.flightTicks());
        data.putInt("death", state.deathTicks());
        data.putFloat("lean", state.leaningPitch());
        data.putFloat("swing", state.swingProgress());
        data.putFloat("sleep", state.sleepYaw());
        data.putString("action", state.useAction());

        return data;
    }

    private static PlayerAnimationState decode(NbtCompound data)
    {
        return new PlayerAnimationState(data.getString("pose"), data.getInt("flags"), data.getInt("use"),
            data.getInt("flight"), data.getInt("death"), data.getFloat("lean"), data.getFloat("swing"),
            data.getFloat("sleep"), data.getString("action"));
    }
}
