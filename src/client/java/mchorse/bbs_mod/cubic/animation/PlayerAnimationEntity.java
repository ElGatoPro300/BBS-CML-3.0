package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.forms.entities.IEntity;

import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import com.mojang.authlib.GameProfile;

import java.util.UUID;

/** Unspawned player with a scoped animation source during model evaluation. */
public final class PlayerAnimationEntity extends OtherClientPlayerEntity
{
    private IEntity target;
    private PlayerAnimationState state = PlayerAnimationState.DEFAULT;
    /** The one of the frame while the animation progress runs on a clock of its own, which does not give it; NaN otherwise. */
    private float transition = Float.NaN;
    /** Whether the item keeps the model it has at rest while it is in use. */
    private boolean itemAtRest;

    public PlayerAnimationEntity(IEntity target)
    {
        this((ClientWorld) target.getWorld(), new GameProfile(UUID.fromString("761b4b24-5625-4fe3-a8f4-91c184dcb609"), "BBSAnimation"));
        this.prepare(target);
    }

    public PlayerAnimationEntity(ClientWorld world, GameProfile profile)
    {
        super(world, profile);
    }

    public void clearAnimationTarget()
    {
        this.target = null;
        this.state = PlayerAnimationState.DEFAULT;
        this.transition = Float.NaN;
    }

    public void prepareItemPose(BipedEntityModel<?> model)
    {
        if (this.target != null)
        {
            PlayerItemPose.prepare(model, this.target);
        }
    }

    public void setItemAtRest(boolean itemAtRest)
    {
        this.itemAtRest = itemAtRest;
    }

    public void setTransition(float transition)
    {
        this.transition = transition;
    }

    public void applyItemPose(BipedEntityModel<?> model, float animationProgress)
    {
        if (this.target != null)
        {
            PlayerItemPose.applyConsumption(model, this.target,
                Float.isNaN(this.transition) ? animationProgress - this.target.getAge() : this.transition);
        }
    }

    public void prepare(IEntity target)
    {
        this.target = target;
        this.state = target.getPlayerAnimationState();
        this.setPose(target.getEntityPose());
        this.preferredHand = this.state.has(PlayerAnimationState.SWINGING_OFFHAND) ? Hand.OFF_HAND : Hand.MAIN_HAND;
        this.deathTime = this.state.deathTicks();
        this.lastHandSwingProgress = target.getHandSwingProgress(0F);
        this.handSwingProgress = target.getHandSwingProgress(1F);
    }

    @Override
    public ItemStack getEquippedStack(EquipmentSlot slot)
    {
        return this.target == null ? super.getEquippedStack(slot) : this.target.getEquipmentStack(slot);
    }

    @Override
    public Arm getMainArm()
    {
        return this.target == null ? super.getMainArm() : (this.state.has(PlayerAnimationState.LEFT_HANDED) ? Arm.LEFT : Arm.RIGHT);
    }

    @Override
    public boolean isUsingItem()
    {
        return this.target == null ? super.isUsingItem() : !this.itemAtRest && this.state.has(PlayerAnimationState.USING_ITEM);
    }

    @Override
    public Hand getActiveHand()
    {
        return this.target == null ? super.getActiveHand() : (this.state.has(PlayerAnimationState.USING_OFFHAND) ? Hand.OFF_HAND : Hand.MAIN_HAND);
    }

    @Override
    public int getItemUseTime()
    {
        return this.target == null ? super.getItemUseTime() : this.state.useTicks();
    }

    @Override
    public int getItemUseTimeLeft()
    {
        if (this.target == null)
        {
            return super.getItemUseTimeLeft();
        }

        ItemStack stack = this.getStackInHand(this.getActiveHand());

        return Math.max(0, stack.getMaxUseTime(this) - this.state.useTicks());
    }

    @Override
    public ItemStack getActiveItem()
    {
        return this.target == null ? super.getActiveItem() : this.getStackInHand(this.getActiveHand());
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
    public boolean isSneaking()
    {
        return this.target == null ? super.isSneaking() : this.target.getEntityPose() == EntityPose.CROUCHING
            || (this.state.pose().equals("STANDING") && this.target.isSneaking());
    }

    @Override
    public Vec3d getVelocity()
    {
        return this.target == null ? super.getVelocity() : this.target.getVelocity();
    }

    @Override
    public float getLeaningPitch(float tickDelta)
    {
        return this.target == null ? super.getLeaningPitch(tickDelta) : this.target.getLeaningPitch(tickDelta);
    }

    @Override
    public boolean hasVehicle()
    {
        return this.target == null ? super.hasVehicle() : this.state.has(PlayerAnimationState.RIDING);
    }

    @Override
    public boolean isTouchingWater()
    {
        return this.target == null ? super.isTouchingWater() : this.target.isTouchingWater();
    }

    @Override
    public boolean isUsingRiptide()
    {
        return this.target == null ? super.isUsingRiptide() : this.target.isUsingRiptide();
    }

    @Override
    public float getHandSwingProgress(float tickDelta)
    {
        return this.target == null ? super.getHandSwingProgress(tickDelta) : this.target.getHandSwingProgress(tickDelta);
    }

    @Override
    public Direction getSleepingDirection()
    {
        return this.target == null ? super.getSleepingDirection() : (this.state.isSleeping() ? Direction.fromRotation(this.state.sleepYaw()) : null);
    }
}
