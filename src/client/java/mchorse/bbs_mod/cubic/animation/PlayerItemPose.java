package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.PlayerAnimationAdapter;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;

/** Shared item poses for procedural rigs and scoped vanilla player forms. */
public final class PlayerItemPose
{
    private PlayerItemPose()
    {}

    public static void prepare(HumanoidRenderState biped, IEntity target)
    {
        biped.swingAnimationType = PlayerAnimationAdapter.getSwingType(target);
        HumanoidModel.ArmPose main = getArmPose(target, InteractionHand.MAIN_HAND);
        HumanoidModel.ArmPose off = getArmPose(target, InteractionHand.OFF_HAND);

        if (main.isTwoHanded())
        {
            off = target.getEquipmentStack(EquipmentSlot.OFFHAND).isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        }

        boolean left = target.getPlayerAnimationState().has(PlayerAnimationState.LEFT_HANDED);

        biped.rightArmPose = left ? off : main;
        biped.leftArmPose = left ? main : off;
    }

    public static void applyConsumption(HumanoidModel<?> biped, IEntity target, float transition)
    {
        /* Vanilla does not raise the arm while eating, so it is an optional addition */
        if (BBSSettings.eatingArmAnimation == null || !BBSSettings.eatingArmAnimation.get())
        {
            return;
        }

        PlayerAnimationState state = target.getPlayerAnimationState();
        ItemUseAnimation action = PlayerAnimationAdapter.getUseAction(target);

        if (!state.has(PlayerAnimationState.USING_ITEM) || state.isSleeping() || state.isDead()
            || (action != ItemUseAnimation.EAT && action != ItemUseAnimation.DRINK))
        {
            return;
        }

        boolean left = state.has(PlayerAnimationState.LEFT_HANDED) != state.has(PlayerAnimationState.USING_OFFHAND);
        ModelPart arm = left ? biped.leftArm : biped.rightArm;
        float progress = Mth.clamp((state.useTicks() + transition) / 4F, 0F, 1F);
        float bob = Mth.sin((state.useTicks() + transition) * 1.7F) * 0.08F;

        arm.xRot = Mth.lerp(progress, arm.xRot, -1.6F + biped.head.xRot * 0.5F + bob);
        arm.yRot = Mth.lerp(progress, arm.yRot, biped.head.yRot + (left ? 0.5F : -0.5F));
        arm.zRot = Mth.lerp(progress, arm.zRot, left ? -0.15F : 0.15F);
    }

    public static HumanoidModel.ArmPose getArmPose(IEntity target, InteractionHand hand)
    {
        ItemStack stack = target.getEquipmentStack(hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        PlayerAnimationState state = target.getPlayerAnimationState();

        if (stack.isEmpty())
        {
            return HumanoidModel.ArmPose.EMPTY;
        }

        if (state.has(PlayerAnimationState.USING_ITEM) && (hand == InteractionHand.OFF_HAND) == state.has(PlayerAnimationState.USING_OFFHAND))
        {
            return switch (PlayerAnimationAdapter.getUseAction(target))
            {
                case BLOCK -> HumanoidModel.ArmPose.BLOCK;
                case BOW -> HumanoidModel.ArmPose.BOW_AND_ARROW;
                case TRIDENT -> HumanoidModel.ArmPose.THROW_TRIDENT;
                case SPEAR -> HumanoidModel.ArmPose.SPEAR;
                case CROSSBOW -> HumanoidModel.ArmPose.CROSSBOW_CHARGE;
                case SPYGLASS -> HumanoidModel.ArmPose.SPYGLASS;
                case TOOT_HORN -> HumanoidModel.ArmPose.TOOT_HORN;
                case BRUSH -> HumanoidModel.ArmPose.BRUSH;
                default -> HumanoidModel.ArmPose.ITEM;
            };
        }

        if (stack.is(Items.CROSSBOW) && (state.has(PlayerAnimationState.CROSSBOW_HOLD)
            || (state.useAction().isEmpty() && CrossbowItem.isCharged(stack))) && target.getHandSwingProgress(1F) == 0F)
        {
            return HumanoidModel.ArmPose.CROSSBOW_HOLD;
        }

        return HumanoidModel.ArmPose.ITEM;
    }

}
