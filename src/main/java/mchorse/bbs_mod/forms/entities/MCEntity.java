package mchorse.bbs_mod.forms.entities;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.mixin.LivingEntityAccessor;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.utils.AABB;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LimbAnimator;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.Map;

public class MCEntity implements IEntity
{
    private Entity mcEntity;
    /** What this entity rides and who rides it in the film (set by the film from the mount tracks). */
    private IEntity mountTarget;
    private IEntity riderTarget;
    private boolean sitting;
    private boolean renderingInUI;
    private PlayerAnimationState recordedAnimation;
    private PlayerAnimationState previousAnimation;
    private int recordedHurtTimer;
    private Map<EquipmentSlot, ItemStack> equipmentOverride;

    private float prevPrevBodyYaw;
    private Vec3d lastVelocity = Vec3d.ZERO;

    private float[] extraVariables = new float[10];
    private float[] prevExtraVariables = new float[10];

    public MCEntity(Entity mcEntity)
    {
        this.mcEntity = mcEntity;
    }

    @Override
    public boolean isRenderingInUI()
    {
        return this.renderingInUI;
    }

    public void setRenderingInUI(boolean ui)
    {
        this.renderingInUI = ui;
    }

    public Entity getMcEntity()
    {
        return this.mcEntity;
    }

    @Override
    public PlayerAnimationState getPlayerAnimationState()
    {
        if (this.recordedAnimation != null)
        {
            return this.recordedAnimation;
        }

        int flags = this.mcEntity.isTouchingWater() ? PlayerAnimationState.TOUCHING_WATER : 0;
        flags |= this.mcEntity.hasVehicle() ? PlayerAnimationState.RIDING : 0;

        if (this.mcEntity instanceof PlayerEntity player && player.getAbilities().flying)
        {
            flags |= PlayerAnimationState.CREATIVE_FLYING;
        }

        if (this.mcEntity instanceof LivingEntity living)
        {
            flags |= living.isUsingItem() ? PlayerAnimationState.USING_ITEM : 0;
            flags |= living.isUsingRiptide() ? PlayerAnimationState.RIPTIDE : 0;
            flags |= living.getMainArm() == Arm.LEFT ? PlayerAnimationState.LEFT_HANDED : 0;
            flags |= living.getActiveHand() == Hand.OFF_HAND ? PlayerAnimationState.USING_OFFHAND : 0;
            flags |= living.preferredHand == Hand.OFF_HAND ? PlayerAnimationState.SWINGING_OFFHAND : 0;
            Direction direction = living.getSleepingDirection();

            return new PlayerAnimationState(living.getPose().name(), flags, living.isUsingItem() ? living.getItemUseTime() : 0,
                living.getGlidingTicks(), living.deathTime, living.getLeaningPitch(1F),
                living.handSwingProgress, direction == null ? 0F : direction.getPositiveHorizontalDegrees(), "",
                living.getMainHandStack().getSwingAnimation().type().name(), Math.max(1, ((LivingEntityAccessor) living).bbs$getHandSwingDuration()));
        }

        return new PlayerAnimationState(this.mcEntity.getPose().name(), flags, 0, 0, 0, 0F, 0F, 0F);
    }

    @Override
    public void setPlayerAnimationState(PlayerAnimationState state)
    {
        this.previousAnimation = this.recordedAnimation;
        this.recordedAnimation = state;
    }

    /**
     * Makes the entity report other stacks than the ones it wears, for the draw of a Trail copy that shows what was held in the past. The real
     * entity is never touched; {@code null} puts the real ones back.
     */
    public void setEquipmentOverride(Map<EquipmentSlot, ItemStack> stacks)
    {
        this.equipmentOverride = stacks;
    }

    /** Puts back the recorded animation states exactly (without shifting the previous one, as {@link #setPlayerAnimationState} does). */
    public void restorePlayerAnimation(PlayerAnimationState recorded, PlayerAnimationState previous)
    {
        this.recordedAnimation = recorded;
        this.previousAnimation = previous;
    }

    public PlayerAnimationState getRecordedPlayerAnimationState()
    {
        return this.recordedAnimation;
    }

    public PlayerAnimationState getPreviousPlayerAnimationState()
    {
        return this.previousAnimation;
    }

    public void setRecordedHurtTimer(int hurtTimer)
    {
        this.recordedHurtTimer = hurtTimer;
    }

    @Override
    public void setWorld(World world)
    {}

    @Override
    public World getWorld()
    {
        return this.mcEntity.getEntityWorld();
    }

    @Override
    public Form getForm()
    {
        Morph morph = Morph.getMorph(this.mcEntity);

        return morph == null ? null : morph.getForm();
    }

    @Override
    public void setForm(Form form)
    {
        Morph morph = Morph.getMorph(this.mcEntity);

        if (morph != null)
        {
            morph.setForm(form);
        }
    }

    @Override
    public ItemStack getEquipmentStack(EquipmentSlot slot)
    {
        if (this.equipmentOverride != null && this.equipmentOverride.containsKey(slot))
        {
            return this.equipmentOverride.get(slot);
        }

        if (this.mcEntity instanceof LivingEntity living)
        {
            return living.getEquippedStack(slot);
        }

        return ItemStack.EMPTY;
    }

    @Override
    public void setEquipmentStack(EquipmentSlot slot, ItemStack stack)
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            living.equipStack(slot, stack == null ? ItemStack.EMPTY : stack);
        }
    }

    @Override
    public int getSelectedSlot()
    {
        if (this.mcEntity instanceof PlayerEntity player)
        {
            return player.getInventory().selectedSlot;
        }

        return 0;
    }

    @Override
    public boolean isSneaking()
    {
        return this.mcEntity.isSneaking();
    }

    @Override
    public void setSneaking(boolean sneaking)
    {
        this.mcEntity.setSneaking(sneaking);
    }

    @Override
    public boolean isSprinting()
    {
        return this.mcEntity.isSprinting();
    }

    @Override
    public void setSprinting(boolean sprinting)
    {
        this.mcEntity.setSprinting(sprinting);
    }

    @Override
    public boolean isOnGround()
    {
        return this.mcEntity.isOnGround();
    }

    @Override
    public void setOnGround(boolean ground)
    {
        this.mcEntity.setOnGround(ground);
    }

    @Override
    public void swingArm()
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            living.swingHand(Hand.MAIN_HAND);
        }
    }

    @Override
    public float getHandSwingProgress(float tickDelta)
    {
        if (this.recordedAnimation != null)
        {
            float current = this.recordedAnimation.swingProgress();
            float previous = this.previousAnimation == null ? current : this.previousAnimation.swingProgress();

            return PlayerAnimationState.interpolateSwing(previous, current, tickDelta);
        }

        if (this.mcEntity instanceof LivingEntity living)
        {
            return living.getHandSwingProgress(tickDelta);
        }

        return 0F;
    }

    @Override
    public int getAge()
    {
        return this.mcEntity.age;
    }

    @Override
    public void setAge(int ticks)
    {
        this.mcEntity.age = ticks;
    }

    @Override
    public float getFallDistance()
    {
        return (float) this.mcEntity.fallDistance;
    }

    @Override
    public void setFallDistance(float fallDistance)
    {
        this.mcEntity.fallDistance = fallDistance;
    }

    @Override
    public int getHurtTimer()
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            return Math.max(living.hurtTime, this.recordedHurtTimer);
        }

        return 0;
    }

    @Override
    public void setHurtTimer(int hurtTimer)
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            living.hurtTime = hurtTimer;
        }
    }

    @Override
    public double getX()
    {
        return this.mcEntity.getX();
    }

    @Override
    public double getPrevX()
    {
        return this.mcEntity.lastRenderX;
    }

    @Override
    public void setPrevX(double x)
    {
        this.mcEntity.lastRenderX = x;
    }

    @Override
    public double getY()
    {
        return this.mcEntity.getY();
    }

    @Override
    public double getPrevY()
    {
        return this.mcEntity.lastRenderY;
    }

    @Override
    public void setPrevY(double y)
    {
        this.mcEntity.lastRenderY = y;
    }

    @Override
    public double getZ()
    {
        return this.mcEntity.getZ();
    }

    @Override
    public double getPrevZ()
    {
        return this.mcEntity.lastRenderZ;
    }

    @Override
    public void setPrevZ(double z)
    {
        this.mcEntity.lastRenderZ = z;
    }

    @Override
    public void setPosition(double x, double y, double z)
    {
        this.mcEntity.setPosition(x, y, z);
    }

    @Override
    public double getEyeHeight()
    {
        return this.mcEntity.getEyeHeight(this.mcEntity.getPose());
    }

    @Override
    public Vec3d getVelocity()
    {
        return this.mcEntity.getVelocity();
    }

    @Override
    public void setVelocity(float x, float y, float z)
    {
        this.mcEntity.setVelocity(x, y, z);
    }

    @Override
    public void setPreviousVelocity(float x, float y, float z)
    {
        this.lastVelocity = new Vec3d(x, y, z);
    }

    @Override
    public float getYaw()
    {
        return this.mcEntity.getYaw();
    }

    @Override
    public float getPrevYaw()
    {
        return this.mcEntity.lastYaw;
    }

    @Override
    public void setYaw(float yaw)
    {
        this.mcEntity.setYaw(yaw);
    }

    @Override
    public void setPrevYaw(float prevYaw)
    {
        this.mcEntity.lastYaw = prevYaw;
    }

    @Override
    public float getHeadYaw()
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            return living.getHeadYaw();
        }

        return this.mcEntity.getYaw();
    }

    @Override
    public float getPrevHeadYaw()
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            return living.lastHeadYaw;
        }

        return this.mcEntity.lastYaw;
    }

    @Override
    public void setHeadYaw(float headYaw)
    {
        this.mcEntity.setHeadYaw(headYaw);
    }

    @Override
    public void setPrevHeadYaw(float prevHeadYaw)
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            living.lastHeadYaw = prevHeadYaw;
        }
    }

    @Override
    public float getPitch()
    {
        return this.mcEntity.getPitch();
    }

    @Override
    public float getPrevPitch()
    {
        return this.mcEntity.lastPitch;
    }

    @Override
    public void setPitch(float pitch)
    {
        this.mcEntity.setPitch(pitch);
    }

    @Override
    public void setPrevPitch(float prevPitch)
    {
        this.mcEntity.lastPitch = prevPitch;
    }

    @Override
    public float getBodyYaw()
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            return living.bodyYaw;
        }

        return this.getHeadYaw();
    }

    @Override
    public float getPrevBodyYaw()
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            return living.lastBodyYaw;
        }

        return this.getPrevHeadYaw();
    }

    @Override
    public float getPrevPrevBodyYaw()
    {
        return this.prevPrevBodyYaw;
    }

    @Override
    public void setBodyYaw(float bodyYaw)
    {
        this.mcEntity.setBodyYaw(bodyYaw);
    }

    @Override
    public void setPrevBodyYaw(float prevBodyYaw)
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            living.lastBodyYaw = prevBodyYaw;
        }
    }

    @Override
    public void setPrevPrevBodyYaw(float prevPrevBodyYaw)
    {
        this.prevPrevBodyYaw = prevPrevBodyYaw;
    }

    @Override
    public float[] getExtraVariables()
    {
        return this.extraVariables;
    }

    @Override
    public float[] getPrevExtraVariables()
    {
        return this.prevExtraVariables;
    }

    @Override
    public AABB getPickingHitbox()
    {
        float w = this.mcEntity.getWidth();
        float h = this.mcEntity.getHeight();

        return new AABB(
            this.getX() - w / 2, this.getY(), this.getZ() - w / 2,
            w, h, w
        );
    }

    @Override
    public void update()
    {
        this.lastVelocity = this.mcEntity.getVelocity();
        this.prevPrevBodyYaw = this.getPrevBodyYaw();

        for (int i = 0; i < this.extraVariables.length; i++)
        {
            this.prevExtraVariables[i] = this.extraVariables[i];
        }
    }

    @Override
    public LimbAnimator getLimbAnimator()
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            return living.limbAnimator;
        }

        return null;
    }

    @Override
    public float getLimbPos(float tickDelta)
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            return living.limbAnimator.getAnimationProgress(tickDelta);
        }

        return 0F;
    }

    @Override
    public float getLimbSpeed(float tickDelta)
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            return living.limbAnimator.getAmplitude(tickDelta);
        }

        return 0F;
    }

    @Override
    public float getLeaningPitch(float tickDelta)
    {
        if (this.recordedAnimation != null)
        {
            return this.interpolateAnimation(this.previousAnimation == null ? this.recordedAnimation.leaningPitch() : this.previousAnimation.leaningPitch(), this.recordedAnimation.leaningPitch(), tickDelta);
        }

        if (this.mcEntity instanceof LivingEntity living)
        {
            return living.getLeaningPitch(tickDelta);
        }

        return 0F;
    }

    @Override
    public boolean isTouchingWater()
    {
        return this.recordedAnimation == null ? this.mcEntity.isTouchingWater() : this.recordedAnimation.has(PlayerAnimationState.TOUCHING_WATER);
    }

    @Override
    public EntityPose getEntityPose()
    {
        return this.recordedAnimation == null ? this.mcEntity.getPose() : PlayerAnimationAdapter.getPose(this.recordedAnimation);
    }

    @Override
    public int getRoll()
    {
        return this.recordedAnimation == null ? (this.mcEntity instanceof LivingEntity living ? living.getGlidingTicks() : 0) : this.recordedAnimation.flightTicks();
    }

    @Override
    public boolean isFallFlying()
    {
        return this.recordedAnimation == null ? (this.mcEntity instanceof LivingEntity living && living.isGliding()) : this.recordedAnimation.isFlying();
    }

    @Override
    public void setFallFlying(boolean fallFlying)
    {}

    @Override
    public Vec3d getRotationVec(float transition)
    {
        return this.mcEntity.getRotationVec(transition);
    }

    @Override
    public Vec3d lerpVelocity(float transition)
    {
        return this.lastVelocity.lerp(this.mcEntity.getVelocity(), transition);
    }

    @Override
    public boolean isUsingRiptide()
    {
        return this.recordedAnimation == null ? (this.mcEntity instanceof LivingEntity living && living.isUsingRiptide()) : this.recordedAnimation.has(PlayerAnimationState.RIPTIDE);
    }

    private float interpolateAnimation(float previous, float current, float tickDelta)
    {
        return previous + (current - previous) * tickDelta;
    }

    @Override
    public IEntity getMountTarget()
    {
        return this.mountTarget;
    }

    @Override
    public void setMountTarget(IEntity mountTarget)
    {
        this.mountTarget = mountTarget;
    }

    @Override
    public IEntity getRiderTarget()
    {
        return this.riderTarget;
    }

    @Override
    public void setRiderTarget(IEntity riderTarget)
    {
        this.riderTarget = riderTarget;
    }

    @Override
    public boolean isSitting()
    {
        return this.sitting;
    }

    @Override
    public void setSitting(boolean sitting)
    {
        this.sitting = sitting;
    }
}
