package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.InteractEntityActionClip;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

import java.util.function.Supplier;

public final class EntityInteractionCapture
{
    private EntityInteractionCapture()
    {}

    public static ActionResult record(PlayerEntity user, Entity target, Hand hand, Vec3d hit, Supplier<ActionResult> original)
    {
        if (!(user instanceof ServerPlayerEntity player) || !BBSMod.getActions().isRecording(player))
        {
            return original.get();
        }

        InteractEntityActionClip clip = new InteractEntityActionClip();
        clip.target.capture(target);
        clip.itemStack.set(user.getStackInHand(hand).copy());
        clip.hand.set(hand == Hand.MAIN_HAND);
        clip.creative.set(user.getAbilities().creativeMode);
        clip.precise.set(hit != null);

        if (hit != null)
        {
            clip.hitX.set(hit.x);
            clip.hitY.set(hit.y);
            clip.hitZ.set(hit.z);
        }

        BBSMod.getActions().changedEntity(target);
        return BBSMod.getActions().capture(player, clip, original, ActionResult::isAccepted);
    }
}
