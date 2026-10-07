package mchorse.bbs_mod.entity;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.entities.MCEntity;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricTrackedDataRegistry;

import net.minecraft.entity.data.TrackedDataHandler;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.util.Identifier;

/** Transports replay animation snapshots through Minecraft's entity tracker. */
public final class ActorAnimationAdapter
{
    public static TrackedDataHandler<NbtCompound> registerHandler()
    {
        TrackedDataHandler<NbtCompound> handler = new TrackedDataHandler<>()
        {
            @Override
            public PacketCodec<? super RegistryByteBuf, NbtCompound> codec()
            {
                return PacketCodecs.NBT_COMPOUND;
            }

            @Override
            public NbtCompound copy(NbtCompound value)
            {
                return value.copy();
            }
        };
        FabricTrackedDataRegistry.register(Identifier.of(BBSMod.MOD_ID, "actor_animation"), handler);
        return handler;
    }

    private ActorAnimationAdapter()
    {}

    public static void applyReplay(int tick, ReplayKeyframes keyframes, ActorEntity actor)
    {
        keyframes.applyPlayerAnimation(tick, actor.getWrappingEntity());
        BBSMod.getReplayTracks().apply(keyframes, tick, actor.getWrappingEntity(), null);
        actor.getWrappingEntity().setRecordedHurtTimer(keyframes.damage.interpolate(tick).intValue());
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
        entity.setRecordedHurtTimer(data.getInt("hurt", 0));

        if (!data.contains("current"))
        {
            entity.setPlayerAnimationState(null);

            return;
        }

        entity.setPlayerAnimationState(decode(data.getCompoundOrEmpty("previous")));
        entity.setPlayerAnimationState(decode(data.getCompoundOrEmpty("current")));
        entity.setAge(data.getInt("age", 0));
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
        return new PlayerAnimationState(data.getString("pose", ""), data.getInt("flags", 0), data.getInt("use", 0),
            data.getInt("flight", 0), data.getInt("death", 0), data.getFloat("lean", 0F), data.getFloat("swing", 0F),
            data.getFloat("sleep", 0F), data.getString("action", ""));
    }
}
