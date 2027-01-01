package mchorse.bbs_mod.forms.entities;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.platform.Swings;
import mchorse.bbs_mod.platform.UseActions;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;

/** Maps persistent pose names without depending on Minecraft enum ordinals. */
public final class PlayerAnimationAdapter
{
    private PlayerAnimationAdapter()
    {}

    /** @return how the entity swings: WHACK, STAB or NONE */
    public static String getSwingType(IEntity entity)
    {
        String type = entity.getPlayerAnimationState().swingType();

        return type.isEmpty() ? Swings.of(entity.getEquipmentStack(EquipmentSlot.MAINHAND)) : type;
    }

    public static String getUseAction(IEntity entity)
    {
        PlayerAnimationState state = entity.getPlayerAnimationState();

        if (UseActions.exists(state.useAction()))
        {
            return state.useAction();
        }

        return UseActions.of(entity.getEquipmentStack(state.has(PlayerAnimationState.USING_OFFHAND) ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND));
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
