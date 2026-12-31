package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.client.render.PreviewEntityIds;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.PlayerAnimationAdapter;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import com.mojang.authlib.GameProfile;

import java.util.UUID;

/** Unspawned player with a scoped animation source during model evaluation. */
public final class PlayerAnimationEntity extends RemotePlayer
{
    private IEntity target;
    private PlayerAnimationState state = PlayerAnimationState.DEFAULT;
    /** The one of the frame while the animation progress runs on a clock of its own, which does not give it; NaN otherwise. */
    private float transition = Float.NaN;
    /** Whether the item keeps the model it has at rest while it is in use. */
    private boolean itemAtRest;

    public PlayerAnimationEntity(IEntity target)
    {
        this((ClientLevel) target.getWorld(), new GameProfile(UUID.fromString("761b4b24-5625-4fe3-a8f4-91c184dcb609"), "BBSAnimation"));
        this.prepare(target);
    }

    public PlayerAnimationEntity(ClientLevel world, GameProfile profile)
    {
        super(world, profile);
        PreviewEntityIds.assign(this);
    }

    public void clearAnimationTarget()
    {
        this.target = null;
        this.state = PlayerAnimationState.DEFAULT;
        this.transition = Float.NaN;
    }

    public void setItemAtRest(boolean itemAtRest)
    {
        this.itemAtRest = itemAtRest;
    }

    public void setTransition(float transition)
    {
        this.transition = transition;
    }

    public void prepare(IEntity target)
    {
        this.target = target;
        this.state = target.getPlayerAnimationState();
        this.setPose(target.getEntityPose());
        this.deathTime = this.state.deathTicks();
        float swing0 = target.getHandSwingProgress(0F);
        float swing1 = target.getHandSwingProgress(1F);

        if (swing1 > 0F || swing0 > 0F)
        {
            this.swingState.currentSwing = PlayerAnimationAdapter.getSwing(target);
            this.swingState.oldAnimation = swing0;
            this.swingState.animation = swing1;
        }
        else
        {
            this.swingState.currentSwing = null;
            this.swingState.oldAnimation = 0F;
            this.swingState.animation = 0F;
        }
    }

    @Override
    public boolean isModelPartShown(PlayerModelPart part)
    {
        return true;
    }

    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot)
    {
        return this.target == null ? super.getItemBySlot(slot) : this.target.getEquipmentStack(slot);
    }

    @Override
    public HumanoidArm getMainArm()
    {
        return this.target == null ? super.getMainArm() : (this.state.has(PlayerAnimationState.LEFT_HANDED) ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
    }

    @Override
    public boolean isUsingItem()
    {
        return this.target == null ? super.isUsingItem() : !this.itemAtRest && this.state.has(PlayerAnimationState.USING_ITEM);
    }

    @Override
    public InteractionHand getUsedItemHand()
    {
        return this.target == null ? super.getUsedItemHand() : (this.state.has(PlayerAnimationState.USING_OFFHAND) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
    }

    @Override
    public int getTicksUsingItem()
    {
        return this.target == null ? super.getTicksUsingItem() : this.state.useTicks();
    }

    @Override
    public int getUseItemRemainingTicks()
    {
        if (this.target == null)
        {
            return super.getUseItemRemainingTicks();
        }

        ItemStack stack = this.getItemInHand(this.getUsedItemHand());

        return Math.max(0, stack.getUseDuration(this) - this.state.useTicks());
    }

    @Override
    public ItemStack getUseItem()
    {
        return this.target == null ? super.getUseItem() : this.getItemInHand(this.getUsedItemHand());
    }

    @Override
    public boolean isFallFlying()
    {
        return this.target == null ? super.isFallFlying() : this.state.isFlying();
    }

    @Override
    public int getFallFlyingTicks()
    {
        return this.target == null ? super.getFallFlyingTicks() : this.state.flightTicks();
    }

    @Override
    public boolean isShiftKeyDown()
    {
        return this.target == null ? super.isShiftKeyDown() : this.target.getEntityPose() == Pose.CROUCHING
            || (this.state.pose().equals("STANDING") && this.target.isSneaking());
    }

    @Override
    public Vec3 getDeltaMovement()
    {
        return this.target == null ? super.getDeltaMovement() : this.target.getVelocity();
    }

    @Override
    public float getSwimAmount(float tickDelta)
    {
        return this.target == null ? super.getSwimAmount(tickDelta) : this.target.getLeaningPitch(tickDelta);
    }

    @Override
    public boolean isPassenger()
    {
        return this.target == null ? super.isPassenger() : this.state.has(PlayerAnimationState.RIDING);
    }

    @Override
    public boolean isInWater()
    {
        return this.target == null ? super.isInWater() : this.target.isTouchingWater();
    }

    @Override
    public boolean isAutoSpinAttack()
    {
        return this.target == null ? super.isAutoSpinAttack() : this.target.isUsingRiptide();
    }

    @Override
    public float getSwingAnimation(float tickDelta)
    {
        return this.target == null ? super.getSwingAnimation(tickDelta) : this.target.getHandSwingProgress(tickDelta);
    }

    @Override
    public Direction getBedOrientation()
    {
        return this.target == null ? super.getBedOrientation() : (this.state.isSleeping() ? Direction.fromYRot(this.state.sleepYaw()) : null);
    }
}
