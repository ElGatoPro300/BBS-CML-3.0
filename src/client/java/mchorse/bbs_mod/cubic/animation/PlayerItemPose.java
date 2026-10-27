package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.PlayerAnimationAdapter;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.consume.UseAction;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;

/** Shared item poses for procedural rigs and scoped vanilla player forms. */
public final class PlayerItemPose
{
    private PlayerItemPose()
    {}

    public static void prepare(BipedEntityRenderState biped, IEntity target)
    {
        biped.swingAnimationType = PlayerAnimationAdapter.getSwingType(target);
        BipedEntityModel.ArmPose main = getArmPose(target, Hand.MAIN_HAND);
        BipedEntityModel.ArmPose off = getArmPose(target, Hand.OFF_HAND);

        if (main.isTwoHanded())
        {
            off = target.getEquipmentStack(EquipmentSlot.OFFHAND).isEmpty() ? BipedEntityModel.ArmPose.EMPTY : BipedEntityModel.ArmPose.ITEM;
        }

        boolean left = target.getPlayerAnimationState().has(PlayerAnimationState.LEFT_HANDED);

        biped.rightArmPose = left ? off : main;
        biped.leftArmPose = left ? main : off;
    }

    public static void applyConsumption(BipedEntityModel<?> biped, IEntity target, float transition)
    {
        /* Vanilla does not raise the arm while eating, so it is an optional addition */
        if (BBSSettings.eatingArmAnimation == null || !BBSSettings.eatingArmAnimation.get())
        {
            return;
        }

        PlayerAnimationState state = target.getPlayerAnimationState();
        UseAction action = PlayerAnimationAdapter.getUseAction(target);

        if (!state.has(PlayerAnimationState.USING_ITEM) || state.isSleeping() || state.isDead()
            || (action != UseAction.EAT && action != UseAction.DRINK))
        {
            return;
        }

        boolean left = state.has(PlayerAnimationState.LEFT_HANDED) != state.has(PlayerAnimationState.USING_OFFHAND);
        ModelPart arm = left ? biped.leftArm : biped.rightArm;
        float progress = MathHelper.clamp((state.useTicks() + transition) / 4F, 0F, 1F);
        float bob = MathHelper.sin((state.useTicks() + transition) * 1.7F) * 0.08F;

        arm.pitch = MathHelper.lerp(progress, arm.pitch, -1.6F + biped.head.pitch * 0.5F + bob);
        arm.yaw = MathHelper.lerp(progress, arm.yaw, biped.head.yaw + (left ? 0.5F : -0.5F));
        arm.roll = MathHelper.lerp(progress, arm.roll, left ? -0.15F : 0.15F);
    }

    public static BipedEntityModel.ArmPose getArmPose(IEntity target, Hand hand)
    {
        ItemStack stack = target.getEquipmentStack(hand == Hand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        PlayerAnimationState state = target.getPlayerAnimationState();

        if (stack.isEmpty())
        {
            return BipedEntityModel.ArmPose.EMPTY;
        }

        if (state.has(PlayerAnimationState.USING_ITEM) && (hand == Hand.OFF_HAND) == state.has(PlayerAnimationState.USING_OFFHAND))
        {
            return switch (PlayerAnimationAdapter.getUseAction(target))
            {
                case BLOCK -> BipedEntityModel.ArmPose.BLOCK;
                case BOW -> BipedEntityModel.ArmPose.BOW_AND_ARROW;
                case TRIDENT -> BipedEntityModel.ArmPose.THROW_TRIDENT;
                case SPEAR -> BipedEntityModel.ArmPose.SPEAR;
                case CROSSBOW -> BipedEntityModel.ArmPose.CROSSBOW_CHARGE;
                case SPYGLASS -> BipedEntityModel.ArmPose.SPYGLASS;
                case TOOT_HORN -> BipedEntityModel.ArmPose.TOOT_HORN;
                case BRUSH -> BipedEntityModel.ArmPose.BRUSH;
                default -> BipedEntityModel.ArmPose.ITEM;
            };
        }

        if (stack.isOf(Items.CROSSBOW) && (state.has(PlayerAnimationState.CROSSBOW_HOLD)
            || (state.useAction().isEmpty() && CrossbowItem.isCharged(stack))) && target.getHandSwingProgress(1F) == 0F)
        {
            return BipedEntityModel.ArmPose.CROSSBOW_HOLD;
        }

        return BipedEntityModel.ArmPose.ITEM;
    }

}
