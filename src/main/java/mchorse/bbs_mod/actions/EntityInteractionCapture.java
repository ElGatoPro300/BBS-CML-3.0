package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.InteractEntityActionClip;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.function.Supplier;

public final class EntityInteractionCapture
{
    private EntityInteractionCapture()
    {}

    public static InteractionResult record(Player user, Entity target, InteractionHand hand, Vec3 hit, Supplier<InteractionResult> original)
    {
        if (!(user instanceof ServerPlayer player) || !BBSMod.getActions().isRecording(player))
        {
            return original.get();
        }

        InteractEntityActionClip clip = new InteractEntityActionClip();
        clip.target.capture(target);
        clip.itemStack.set(user.getItemInHand(hand).copy());
        clip.hand.set(hand == InteractionHand.MAIN_HAND);
        clip.creative.set(user.getAbilities().instabuild);
        clip.precise.set(hit != null);

        if (hit != null)
        {
            clip.hitX.set(hit.x);
            clip.hitY.set(hit.y);
            clip.hitZ.set(hit.z);
        }

        BBSMod.getActions().changedEntity(target);
        return BBSMod.getActions().capture(player, clip, original, InteractionResult::consumesAction);
    }
}
