package mchorse.bbs_mod.forms.entities;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.SwingAnimationType;
import net.minecraft.world.item.component.SwingAnimation;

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

        return entity.getEquipmentStack(EquipmentSlot.MAINHAND).getAttackAnimation().type();
    }

    public static LivingEntity.SwingDescription getSwing(IEntity entity)
    {
        PlayerAnimationState state = entity.getPlayerAnimationState();
        InteractionHand hand = state.has(PlayerAnimationState.SWINGING_OFFHAND) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        int duration = Math.max(1, state.swingDuration());

        return new LivingEntity.SwingDescription(hand, new SwingAnimation(getSwingType(entity), duration), duration);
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
