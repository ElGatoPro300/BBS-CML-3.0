package mchorse.bbs_mod.platform;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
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
        return entity.hurt(source, amount);
    }

    public static void kill(LivingEntity entity)
    {
        entity.kill();
    }

    /** Drops a stack where the entity is. */
    public static void drop(Entity entity, ItemStack stack)
    {
        entity.spawnAtLocation(stack);
    }

    /** @return the source of the commands the entity runs by itself */
    public static CommandSourceStack commands(Entity entity)
    {
        return entity.createCommandSourceStack();
    }

    /** How far a player went, for the swing of its hands. */
    public static float walked(Player player)
    {
        return player.walkDist;
    }

    /** @return how much is left of the cooldown of the item, from 1 to 0 */
    public static float cooldown(Player player, ItemStack stack, float transition)
    {
        return player.getCooldowns().getCooldownPercent(stack.getItem(), transition);
    }

    public static void swingLegs(WalkAnimationState legs, float speed)
    {
        legs.update(speed, 0.4F);
    }

    /** Writes a line in the chat of the player. */
    public static void say(Player player, Component message)
    {
        player.sendSystemMessage(message);
    }
}
