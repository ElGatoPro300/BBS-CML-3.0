package mchorse.bbs_mod.entity;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.entities.MCEntity;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricTrackedDataRegistry;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.resources.Identifier;

/** Transports replay animation snapshots through Minecraft's entity tracker. */
public final class ActorAnimationAdapter
{
    public static EntityDataSerializer<CompoundTag> registerHandler()
    {
        EntityDataSerializer<CompoundTag> handler = new EntityDataSerializer<>()
        {
            @Override
            public StreamCodec<? super RegistryFriendlyByteBuf, CompoundTag> codec()
            {
                return ByteBufCodecs.COMPOUND_TAG;
            }

            @Override
            public CompoundTag copy(CompoundTag value)
            {
                return value.copy();
            }
        };
        FabricTrackedDataRegistry.register(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "actor_animation"), handler);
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
        entity.setRecordedHurtTimer(data.getIntOr("hurt", 0));

        if (!data.contains("current"))
        {
            entity.setPlayerAnimationState(null);

            return;
        }

        entity.setPlayerAnimationState(decode(data.getCompoundOrEmpty("previous")));
        entity.setPlayerAnimationState(decode(data.getCompoundOrEmpty("current")));
        entity.setAge(data.getIntOr("age", 0));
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

        return data;
    }

    private static PlayerAnimationState decode(CompoundTag data)
    {
        return new PlayerAnimationState(data.getStringOr("pose", ""), data.getIntOr("flags", 0), data.getIntOr("use", 0),
            data.getIntOr("flight", 0), data.getIntOr("death", 0), data.getFloatOr("lean", 0F), data.getFloatOr("swing", 0F),
            data.getFloatOr("sleep", 0F), data.getStringOr("action", ""));
    }
}
