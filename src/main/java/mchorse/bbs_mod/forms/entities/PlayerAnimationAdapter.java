package mchorse.bbs_mod.forms.entities;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;

import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.consume.UseAction;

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
