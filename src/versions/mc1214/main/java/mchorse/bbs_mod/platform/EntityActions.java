package mchorse.bbs_mod.platform;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.WalkAnimationState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** What is done to entities, which needs the world of the server in some versions. */
public final class EntityActions
{
    private EntityActions()
    {}

    /** @return whether it was hurt, which only happens in the server */
    public static boolean hurt(Entity entity, DamageSource source, float amount)
    {
        return entity.level() instanceof ServerLevel world && entity.hurtServer(world, source, amount);
    }

    public static void kill(LivingEntity entity)
    {
        if (entity.level() instanceof ServerLevel world)
        {
            entity.kill(world);
        }
    }

    /** Drops a stack where the entity is. */
    public static void drop(Entity entity, ItemStack stack)
    {
        if (entity.level() instanceof ServerLevel world)
        {
            entity.spawnAtLocation(world, stack);
        }
    }

    /** @return the source of the commands the entity runs by itself */
    public static CommandSourceStack commands(Entity entity)
    {
        if (entity instanceof ServerPlayer player)
        {
            return player.createCommandSourceStack();
        }

        return entity.createCommandSourceStackForNameResolution((ServerLevel) entity.level());
    }

    /** How far a player went, for the swing of its hands. */
    public static float walked(Player player)
    {
        return player.flyDist;
    }

    /** @return how much is left of the cooldown of the item, from 1 to 0 */
    public static float cooldown(Player player, ItemStack stack, float transition)
    {
        return player.getCooldowns().getCooldownPercent(stack, transition);
    }

    public static void swingLegs(WalkAnimationState legs, float speed)
    {
        legs.update(speed, 0.4F, 1F);
    }

    /** Writes a line in the chat of the player. */
    public static void say(Player player, Component message)
    {
        player.displayClientMessage(message, false);
    }
}
