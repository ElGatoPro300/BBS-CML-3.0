package mchorse.bbs_mod.forms.entities;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.utils.AABB;

import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.WalkAnimationState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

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
    private Vec3 lastVelocity = Vec3.ZERO;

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

        int flags = this.mcEntity.isInWater() ? PlayerAnimationState.TOUCHING_WATER : 0;
        flags |= this.mcEntity.isPassenger() ? PlayerAnimationState.RIDING : 0;

        if (this.mcEntity instanceof Player player && player.getAbilities().flying)
        {
            flags |= PlayerAnimationState.CREATIVE_FLYING;
        }

        if (this.mcEntity instanceof LivingEntity living)
        {
            flags |= living.isUsingItem() ? PlayerAnimationState.USING_ITEM : 0;
            flags |= living.isAutoSpinAttack() ? PlayerAnimationState.RIPTIDE : 0;
            flags |= living.getMainArm() == HumanoidArm.LEFT ? PlayerAnimationState.LEFT_HANDED : 0;
            flags |= living.getUsedItemHand() == InteractionHand.OFF_HAND ? PlayerAnimationState.USING_OFFHAND : 0;
            flags |= (living.getCurrentSwing() != null && living.getCurrentSwing().hand() == InteractionHand.OFF_HAND) ? PlayerAnimationState.SWINGING_OFFHAND : 0;
            Direction direction = living.getBedOrientation();
            LivingEntity.SwingDescription swing = living.getCurrentSwing();

            return new PlayerAnimationState(living.getPose().name(), flags, living.isUsingItem() ? living.getTicksUsingItem() : 0,
                living.getFallFlyingTicks(), living.deathTime, living.getSwimAmount(1F),
                living.getSwingAnimation(1F), direction == null ? 0F : direction.toYRot(), "",
                (swing == null ? living.getMainHandItem().getAttackAnimation() : swing.animation()).type().name(),
                Math.max(1, swing == null ? living.getMainHandItem().getAttackAnimation().duration() : swing.durationTicks()));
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
    public void setWorld(Level world)
    {}

    @Override
    public Level getWorld()
    {
        return this.mcEntity.level();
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
            return living.getItemBySlot(slot);
        }

        return ItemStack.EMPTY;
    }

    @Override
    public void setEquipmentStack(EquipmentSlot slot, ItemStack stack)
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            living.setItemSlot(slot, stack == null ? ItemStack.EMPTY : stack);
        }
    }

    @Override
    public int getSelectedSlot()
    {
        if (this.mcEntity instanceof Player player)
        {
            return player.getInventory().selected;
        }

        return 0;
    }

    @Override
    public boolean isSneaking()
    {
        return this.mcEntity.isShiftKeyDown();
    }

    @Override
    public void setSneaking(boolean sneaking)
    {
        this.mcEntity.setShiftKeyDown(sneaking);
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
        return this.mcEntity.onGround();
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
            living.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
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
            return living.getSwingAnimation(tickDelta);
        }

        return 0F;
    }

    @Override
    public int getAge()
    {
        return this.mcEntity.tickCount;
    }

    @Override
    public void setAge(int ticks)
    {
        this.mcEntity.tickCount = ticks;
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
        return this.mcEntity.xOld;
    }

    @Override
    public void setPrevX(double x)
    {
        this.mcEntity.xOld = x;
    }

    @Override
    public double getY()
    {
        return this.mcEntity.getY();
    }

    @Override
    public double getPrevY()
    {
        return this.mcEntity.yOld;
    }

    @Override
    public void setPrevY(double y)
    {
        this.mcEntity.yOld = y;
    }

    @Override
    public double getZ()
    {
        return this.mcEntity.getZ();
    }

    @Override
    public double getPrevZ()
    {
        return this.mcEntity.zOld;
    }

    @Override
    public void setPrevZ(double z)
    {
        this.mcEntity.zOld = z;
    }

    @Override
    public void setPosition(double x, double y, double z)
    {
        this.mcEntity.setPos(x, y, z);
    }

    @Override
    public double getEyeHeight()
    {
        return this.mcEntity.getEyeHeight(this.mcEntity.getPose());
    }

    @Override
    public Vec3 getVelocity()
    {
        return this.mcEntity.getDeltaMovement();
    }

    @Override
    public void setVelocity(float x, float y, float z)
    {
        this.mcEntity.setDeltaMovement(x, y, z);
    }

    @Override
    public void setPreviousVelocity(float x, float y, float z)
    {
        this.lastVelocity = new Vec3(x, y, z);
    }

    @Override
    public float getYaw()
    {
        return this.mcEntity.getYRot();
    }

    @Override
    public float getPrevYaw()
    {
        return this.mcEntity.yRotO;
    }

    @Override
    public void setYaw(float yaw)
    {
        this.mcEntity.setYRot(yaw);
    }

    @Override
    public void setPrevYaw(float prevYaw)
    {
        this.mcEntity.yRotO = prevYaw;
    }

    @Override
    public float getHeadYaw()
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            return living.getYHeadRot();
        }

        return this.mcEntity.getYRot();
    }

    @Override
    public float getPrevHeadYaw()
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            return living.yHeadRotO;
        }

        return this.mcEntity.yRotO;
    }

    @Override
    public void setHeadYaw(float headYaw)
    {
        this.mcEntity.setYHeadRot(headYaw);
    }

    @Override
    public void setPrevHeadYaw(float prevHeadYaw)
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            living.yHeadRotO = prevHeadYaw;
        }
    }

    @Override
    public float getPitch()
    {
        return this.mcEntity.getXRot();
    }

    @Override
    public float getPrevPitch()
    {
        return this.mcEntity.xRotO;
    }

    @Override
    public void setPitch(float pitch)
    {
        this.mcEntity.setXRot(pitch);
    }

    @Override
    public void setPrevPitch(float prevPitch)
    {
        this.mcEntity.xRotO = prevPitch;
    }

    @Override
    public float getBodyYaw()
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            return living.yBodyRot;
        }

        return this.getHeadYaw();
    }

    @Override
    public float getPrevBodyYaw()
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            return living.yBodyRotO;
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
        this.mcEntity.setYBodyRot(bodyYaw);
    }

    @Override
    public void setPrevBodyYaw(float prevBodyYaw)
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            living.yBodyRotO = prevBodyYaw;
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
        float w = this.mcEntity.getBbWidth();
        float h = this.mcEntity.getBbHeight();

        return new AABB(
            this.getX() - w / 2, this.getY(), this.getZ() - w / 2,
            w, h, w
        );
    }

    @Override
    public void update()
    {
        this.lastVelocity = this.mcEntity.getDeltaMovement();
        this.prevPrevBodyYaw = this.getPrevBodyYaw();

        for (int i = 0; i < this.extraVariables.length; i++)
        {
            this.prevExtraVariables[i] = this.extraVariables[i];
        }
    }

    @Override
    public WalkAnimationState getLimbAnimator()
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            return living.walkAnimation;
        }

        return null;
    }

    @Override
    public float getLimbPos(float tickDelta)
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            return living.walkAnimation.position(tickDelta);
        }

        return 0F;
    }

    @Override
    public float getLimbSpeed(float tickDelta)
    {
        if (this.mcEntity instanceof LivingEntity living)
        {
            return living.walkAnimation.speed(tickDelta);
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
            return living.getSwimAmount(tickDelta);
        }

        return 0F;
    }

    @Override
    public boolean isTouchingWater()
    {
        return this.recordedAnimation == null ? this.mcEntity.isInWater() : this.recordedAnimation.has(PlayerAnimationState.TOUCHING_WATER);
    }

    @Override
    public Pose getEntityPose()
    {
        return this.recordedAnimation == null ? this.mcEntity.getPose() : PlayerAnimationAdapter.getPose(this.recordedAnimation);
    }

    @Override
    public int getRoll()
    {
        return this.recordedAnimation == null ? (this.mcEntity instanceof LivingEntity living ? living.getFallFlyingTicks() : 0) : this.recordedAnimation.flightTicks();
    }

    @Override
    public boolean isFallFlying()
    {
        return this.recordedAnimation == null ? (this.mcEntity instanceof LivingEntity living && living.isFallFlying()) : this.recordedAnimation.isFlying();
    }

    @Override
    public void setFallFlying(boolean fallFlying)
    {}

    @Override
    public Vec3 getRotationVec(float transition)
    {
        return this.mcEntity.getViewVector(transition);
    }

    @Override
    public Vec3 lerpVelocity(float transition)
    {
        return this.lastVelocity.lerp(this.mcEntity.getDeltaMovement(), transition);
    }

    @Override
    public boolean isUsingRiptide()
    {
        return this.recordedAnimation == null ? (this.mcEntity instanceof LivingEntity living && living.isAutoSpinAttack()) : this.recordedAnimation.has(PlayerAnimationState.RIPTIDE);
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
