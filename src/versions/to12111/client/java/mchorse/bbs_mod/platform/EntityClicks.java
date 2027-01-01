package mchorse.bbs_mod.platform;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.EntityHitResult;

import java.util.function.Predicate;

/** What the use key does to an entity. */
public final class EntityClicks
{
    private EntityClicks()
    {}

    /**
     * @param done says whether a result is the last one
     * @return whether any of the results was the last one
     */
    public static boolean use(MultiPlayerGameMode interactions, LocalPlayer player, EntityHitResult hit, InteractionHand hand, Predicate<InteractionResult> done)
    {
        return done.test(interactions.interactAt(player, hit.getEntity(), hit, hand))
            || done.test(interactions.interact(player, hit.getEntity(), hand));
    }
}
