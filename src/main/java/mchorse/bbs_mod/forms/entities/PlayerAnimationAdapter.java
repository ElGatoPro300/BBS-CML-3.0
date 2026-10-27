package mchorse.bbs_mod.forms.entities;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;

import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.consume.UseAction;
import net.minecraft.util.SwingAnimationType;

/** Maps persistent pose names without depending on Minecraft enum ordinals. */
public final class PlayerAnimationAdapter
{
    private PlayerAnimationAdapter()
    {}

    public static UseAction getUseAction(IEntity entity)
    {
        PlayerAnimationState state = entity.getPlayerAnimationState();

        if (!state.useAction().isEmpty())
        {
            try
            {
                return UseAction.valueOf(state.useAction());
            }
            catch (IllegalArgumentException exception)
            {}
        }

        return entity.getEquipmentStack(state.has(PlayerAnimationState.USING_OFFHAND) ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND).getUseAction();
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

    public static EntityPose getPose(PlayerAnimationState state)
    {
        try
        {
            return EntityPose.valueOf(state.pose());
        }
        catch (IllegalArgumentException exception)
        {
            return EntityPose.STANDING;
        }
    }
}
