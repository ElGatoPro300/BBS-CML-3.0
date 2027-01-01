package mchorse.bbs_mod.platform;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** What a player does to an entity with the use key. */
public final class EntityUses
{
    private EntityUses()
    {}

    /** @param hit from the position of the entity */
    public static void useAt(Player player, Entity entity, InteractionHand hand, Vec3 hit)
    {
        entity.interact(player, hand, hit);
    }

    public static void use(Player player, Entity entity, InteractionHand hand)
    {
        player.interactOn(entity, hand, entity.position());
    }
}
