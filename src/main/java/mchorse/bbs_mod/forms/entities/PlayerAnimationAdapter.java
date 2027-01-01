package mchorse.bbs_mod.forms.entities;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemUseAnimation;

/** Maps persistent pose names without depending on Minecraft enum ordinals. */
public final class PlayerAnimationAdapter
{
    private PlayerAnimationAdapter()
    {}

    public static ItemUseAnimation getUseAction(IEntity entity)
    {
        PlayerAnimationState state = entity.getPlayerAnimationState();

        if (!state.useAction().isEmpty())
        {
            try
            {
                return ItemUseAnimation.valueOf(state.useAction());
            }
            catch (IllegalArgumentException exception)
            {}
        }

        return entity.getEquipmentStack(state.has(PlayerAnimationState.USING_OFFHAND) ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND).getUseAnimation();
    }

    public static Pose getPose(PlayerAnimationState state)
    {
        try
        {
            return Pose.valueOf(state.pose());
        }
        catch (IllegalArgumentException exception)
        {
            return Pose.STANDING;
        }
    }
}
