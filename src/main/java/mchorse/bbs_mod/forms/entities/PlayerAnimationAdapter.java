package mchorse.bbs_mod.forms.entities;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.SwingAnimationType;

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

    public static SwingAnimationType getSwingType(IEntity entity)
    {
        String type = entity.getPlayerAnimationState().swingType();

        if (!type.isEmpty())
        {
            try
            {
                return SwingAnimationType.valueOf(type);
            }
            catch (IllegalArgumentException exception)
            {}
        }

        return entity.getEquipmentStack(EquipmentSlot.MAINHAND).getSwingAnimation().type();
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
