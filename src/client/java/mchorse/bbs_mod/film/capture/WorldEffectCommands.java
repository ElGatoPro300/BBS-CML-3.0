package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.actions.ActionEntityData;
import mchorse.bbs_mod.actions.types.chat.CommandActionClip;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** Command clips that put things of the world in the film: an entity summoned, a block set. */
final class WorldEffectCommands
{
    /** What belongs to the moment or to the world, not to the entity that is summoned. */
    private static final List<String> SUMMON_STRIPPED_KEYS = List.of(
        "Pos", "Motion", "Rotation", "FallDistance", "Fire", "Air", "OnGround", "Invulnerable", "PortalCooldown", "UUID", "Dimension", "World"
    );

    private WorldEffectCommands()
    {}

    /** A {@code summon} of the entity, with its position and speed, at the tick. */
    static void addSummon(Replay replay, int tick, Entity entity)
    {
        CompoundTag nbt = ActionEntityData.capture(entity);

        for (String key : SUMMON_STRIPPED_KEYS)
        {
            nbt.remove(key);
        }

        Vec3 position = entity.position();
        Vec3 velocity = entity.getDeltaMovement();

        /*
         * A projectile is first seen after its first move: it was shot from where it stood the tick before, with the step it
         * just made. Summoning it there puts it at the hand that threw it, not a step ahead, and the first move of the copy
         * is checked against the blocks like the first move of the original.
         */
        if (entity instanceof Projectile && entity.tickCount == 1)
        {
            Vec3 before = new Vec3(entity.xo, entity.yo, entity.zo);
            Vec3 step = position.subtract(before);

            if (step.lengthSqr() > 1.0E-8D)
            {
                position = before;
                velocity = step;
            }
        }

        ListTag motion = new ListTag();

        motion.add(DoubleTag.valueOf(velocity.x));
        motion.add(DoubleTag.valueOf(velocity.y));
        motion.add(DoubleTag.valueOf(velocity.z));
        nbt.put("Motion", motion);

        String command = "summon " + BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType())
            + String.format(Locale.US, " %.5f %.5f %.5f", position.x, position.y, position.z)
            + (nbt.isEmpty() ? "" : " " + nbt);

        addCommand(replay, tick, command);
    }

    /** A {@code setblock} that puts the block state at the position, at the tick. */
    static void addSetblock(Replay replay, int tick, BlockPos pos, BlockState state)
    {
        addCommand(replay, tick, "setblock " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " " + formatState(state));
    }

    static String formatState(BlockState state)
    {
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        String properties = state.getValues().entrySet().stream()
            .map((entry) -> entry.getKey().getName() + "=" + entry.getValue())
            .collect(Collectors.joining(","));

        return properties.isEmpty() ? id : id + "[" + properties + "]";
    }

    private static void addCommand(Replay replay, int tick, String command)
    {
        BaseValue.edit(replay.actions, (actions) ->
        {
            CommandActionClip clip = new CommandActionClip();

            clip.tick.set(tick);
            clip.duration.set(1);
            clip.command.set(command);
            actions.addClip(clip);
        });
    }
}
