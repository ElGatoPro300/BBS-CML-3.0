package mchorse.bbs_mod.forms.entities;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.utils.AABB;

import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LimbAnimator;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;

public class StubEntity implements IEntity
{
    private World world;
    /** What this entity rides and who rides it in the film (set by the film from the mount tracks). */
    private IEntity mountTarget;
    private IEntity riderTarget;
    private boolean sitting;
    private PlayerAnimationState playerAnimation;
    private PlayerAnimationState previousAnimation;
    private Vec3d previousVelocity = Vec3d.ZERO;
    private int age;
    /** How far the clock of the animations is from the age, and how fast it runs. */
    private float animationShift;
    private float animationSpeed = 1F;

    private Form form;
    private boolean sneaking;
    private boolean sprinting;
    private boolean onGround = true;
    private float fallDistance;
    private int hurtTimer;

    private double prevX;
    private double prevY;
    private double prevZ;
    private double x;
    private double y;
    private double z;

    private float prevYaw;
    private float prevHeadYaw;
    private float prevPitch;
    private float prevBodyYaw;
    private float prevPrevBodyYaw;

    private float yaw;
    private float headYaw;
    private float pitch;
    private float bodyYaw;

    /** Matches the LivingEntity hand swing duration. */
    private static final int HAND_SWING_DURATION = 6;

    private boolean liveHurtAnimationSuppressed;
    private boolean handSwinging;
    private int handSwingTicks;
    private float handSwingProgress;
    private float prevHandSwingProgress;

    private Vec3d velocity = Vec3d.ZERO;

    private float[] extraVariables = new float[10];
    private float[] prevExtraVariables = new float[10];

    private LimbAnimator limbAnimator = new LimbAnimator();
    private final Map<EquipmentSlot, ItemStack> items = new HashMap<>();

    public StubEntity(World world)
    {
        this.world = world;
    }

    public StubEntity()
    {
        for (EquipmentSlot value : EquipmentSlot.values())
        {
            this.items.put(value, ItemStack.EMPTY);
        }
    }

    @Override
    public PlayerAnimationState getPlayerAnimationState()
    {
        return this.playerAnimation == null ? PlayerAnimationState.DEFAULT : this.playerAnimation;
    }

    @Override
    public void setPlayerAnimationState(PlayerAnimationState state)
    {
        this.previousAnimation = this.playerAnimation;
        this.playerAnimation = state;
    }

    @Override
    public void setWorld(World world)
    {
        this.world = world;
    }

    @Override
    public World getWorld()
    {
        return this.world;
    }

    @Override
    public Form getForm()
    {
        return this.form;
    }

    @Override
    public void setForm(Form form)
    {
        this.form = form;
    }

    @Override
    public ItemStack getEquipmentStack(EquipmentSlot slot)
    {
        return this.items.getOrDefault(slot, ItemStack.EMPTY);
    }

    @Override
    public void setEquipmentStack(EquipmentSlot slot, ItemStack stack)
    {
        if (stack == null)
        {
            stack = ItemStack.EMPTY;
        }

        this.items.put(slot, stack);
    }

    @Override
    public int getSelectedSlot()
    {
        return 0;
    }

    @Override
    public boolean isSneaking()
    {
        return this.sneaking;
    }

    @Override
    public void setSneaking(boolean sneaking)
    {
        this.sneaking = sneaking;
    }

    @Override
    public boolean isSprinting()
    {
        return this.sprinting;
    }

    @Override
    public void setSprinting(boolean sprinting)
    {
        this.sprinting = sprinting;
    }

    @Override
    public boolean isOnGround()
    {
        return this.onGround;
    }

    @Override
    public void setOnGround(boolean ground)
    {
        this.onGround = ground;
    }

    @Override
    public void swingArm()
    {
        /* Match LivingEntity.swingHand: a restart is allowed from about half the swing.
         * Progress is not wiped, because zeroing it snapped the torso and arms when a
         * second swipe clip fired while the previous swing was still blending */
        if (!this.handSwinging || this.handSwingTicks >= HAND_SWING_DURATION / 2 || this.handSwingTicks < 0)
        {
            this.handSwinging = true;

            /* Starts at -1 so the first tick lands on 0 */
            this.handSwingTicks = -1;
        }
    }

    public boolean isHandSwinging()
    {
        return this.handSwinging;
    }

    /**
     * Film editor stubs stop updating while paused, so the previous swing progress can
     * stay high after a swipe ends. The swing progress then wraps toward 1 forever,
     * which blocks the procedural idle. Call it while the playhead is parked; it does
     * not advance a swing in progress.
     */
    public void settleFinishedHandSwing()
    {
        if (!this.handSwinging && this.handSwingProgress == 0F)
        {
            this.prevHandSwingProgress = 0F;
        }
    }

    private void tickHandSwing()
    {
        this.prevHandSwingProgress = this.handSwingProgress;

        if (this.handSwinging)
        {
            this.handSwingTicks += 1;

            if (this.handSwingTicks >= HAND_SWING_DURATION)
            {
                this.handSwingTicks = 0;
                this.handSwinging = false;
            }
        }
        else
        {
            this.handSwingTicks = 0;
        }

        this.handSwingProgress = this.handSwingTicks < 0 ? 0F : (float) this.handSwingTicks / (float) HAND_SWING_DURATION;
    }

    @Override
    public float getHandSwingProgress(float tickDelta)
    {
        if (this.playerAnimation != null)
        {
            float previous = this.previousAnimation == null ? this.playerAnimation.swingProgress() : this.previousAnimation.swingProgress();

            return PlayerAnimationState.interpolateSwing(previous, this.playerAnimation.swingProgress(), tickDelta);
        }

        /* Just started and not ticked yet: expose the first step so a paused or
         * transition-0 scrub is not stuck at progress 0 */
        if (this.handSwinging && this.handSwingTicks < 0 && this.handSwingProgress == 0F)
        {
            float start = tickDelta > 0F ? tickDelta : 1F;

            return start / HAND_SWING_DURATION;
        }

        if (!this.handSwinging && this.handSwingProgress == 0F && this.prevHandSwingProgress == 0F)
        {
            return 0F;
        }

        float delta = this.handSwingProgress - this.prevHandSwingProgress;

        if (delta < 0F)
        {
            delta += 1F;
        }

        return this.prevHandSwingProgress + delta * Math.max(0F, tickDelta);
    }

    @Override
    public int getAge()
    {
        return this.age;
    }

    @Override
    public void setAge(int ticks)
    {
        this.age = ticks;
    }

    @Override
    public float getAnimationAge(float transition)
    {
        return this.age + this.animationShift + transition * this.animationSpeed;
    }

    public void setAnimationClock(float shift, float speed)
    {
        this.animationShift = shift;
        this.animationSpeed = speed;
    }

    public void setAnimationSpeed(float speed)
    {
        this.animationSpeed = speed;
    }

    public float getAnimationShift()
    {
        return this.animationShift;
    }

    public float getAnimationSpeed()
    {
        return this.animationSpeed;
    }

    @Override
    public float getFallDistance()
    {
        return this.fallDistance;
    }

    @Override
    public void setFallDistance(float fallDistance)
    {
        this.fallDistance = fallDistance;
    }

    @Override
    public int getHurtTimer()
    {
        return this.hurtTimer;
    }

    @Override
    public void setHurtTimer(int hurtTimer)
    {
        this.hurtTimer = hurtTimer;
    }

    @Override
    public boolean isLiveHurtAnimationSuppressed()
    {
        return this.liveHurtAnimationSuppressed;
    }

    public void setLiveHurtAnimationSuppressed(boolean suppressed)
    {
        this.liveHurtAnimationSuppressed = suppressed;
    }

    @Override
    public double getX()
    {
        return this.x;
    }

    @Override
    public double getPrevX()
    {
        return this.prevX;
    }

    @Override
    public void setPrevX(double x)
    {
        this.prevX = x;
    }

    @Override
    public double getY()
    {
        return this.y;
    }

    @Override
    public double getPrevY()
    {
        return this.prevY;
    }

    @Override
    public void setPrevY(double y)
    {
        this.prevY = y;
    }

    @Override
    public double getZ()
    {
        return this.z;
    }

    @Override
    public double getPrevZ()
    {
        return this.prevZ;
    }

    @Override
    public void setPrevZ(double z)
    {
        this.prevZ = z;
    }

    @Override
    public void setPosition(double x, double y, double z)
    {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public double getEyeHeight()
    {
        return 1.8F * 0.9F;
    }

    @Override
    public Vec3d getVelocity()
    {
        return this.velocity;
    }

    @Override
    public void setVelocity(float x, float y, float z)
    {
        this.previousVelocity = this.velocity;
        this.velocity = new Vec3d(x, y, z);
    }

    @Override
    public void setPreviousVelocity(float x, float y, float z)
    {
        this.previousVelocity = new Vec3d(x, y, z);
    }

    @Override
    public float getYaw()
    {
        return this.yaw;
    }

    @Override
    public float getPrevYaw()
    {
        return this.prevYaw;
    }

    @Override
    public void setYaw(float yaw)
    {
        this.yaw = yaw;
    }

    @Override
    public void setPrevYaw(float prevYaw)
    {
        this.prevYaw = prevYaw;
    }

    @Override
    public float getHeadYaw()
    {
        return this.headYaw;
    }

    @Override
    public float getPrevHeadYaw()
    {
        return this.prevHeadYaw;
    }

    @Override
    public void setHeadYaw(float headYaw)
    {
        this.headYaw = headYaw;
    }

    @Override
    public void setPrevHeadYaw(float prevHeadYaw)
    {
        this.prevHeadYaw = prevHeadYaw;
    }

    @Override
    public float getPitch()
    {
        return this.pitch;
    }

    @Override
    public float getPrevPitch()
    {
        return this.prevPitch;
    }

    @Override
    public void setPitch(float pitch)
    {
        this.pitch = pitch;
    }

    @Override
    public void setPrevPitch(float prevPitch)
    {
        this.prevPitch = prevPitch;
    }

    @Override
    public float getBodyYaw()
    {
        return this.bodyYaw;
    }

    @Override
    public float getPrevBodyYaw()
    {
        return this.prevBodyYaw;
    }

    @Override
    public float getPrevPrevBodyYaw()
    {
        return this.prevPrevBodyYaw;
    }

    @Override
    public void setBodyYaw(float bodyYaw)
    {
        this.bodyYaw = bodyYaw;
    }

    @Override
    public void setPrevBodyYaw(float prevBodyYaw)
    {
        this.prevBodyYaw = prevBodyYaw;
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
        Form form = this.getForm();
        float w = 0.6F;
        float h = 1.8F;

        if (form != null && form.hitbox.get())
        {
            w = form.hitboxWidth.get();
            h = form.hitboxHeight.get();
        }

        return new AABB(
            this.getX() - w / 2, this.getY(), this.getZ() - w / 2,
            w, h, w
        );
    }

    @Override
    public void update()
    {
        float delta = (float) MathHelper.magnitude(this.x - this.prevX, 0D, this.z - this.prevZ);
        float speed = Math.min(delta * 4F, 1F);

        this.limbAnimator.updateLimbs(speed, 0.4F, 1F);

        this.tickHandSwing();
        this.age += 1;
        this.animationShift += this.animationSpeed - 1F;

        this.prevX = this.x;
        this.prevY = this.y;
        this.prevZ = this.z;

        this.prevPrevBodyYaw = this.prevBodyYaw;

        this.prevYaw = this.yaw;
        this.prevHeadYaw = this.headYaw;
        this.prevPitch = this.pitch;
        this.prevBodyYaw = this.bodyYaw;

        for (int i = 0; i < this.extraVariables.length; i++)
        {
            this.prevExtraVariables[i] = this.extraVariables[i];
        }
    }

    @Override
    public LimbAnimator getLimbAnimator()
    {
        return this.limbAnimator;
    }

    @Override
    public float getLimbPos(float tickDelta)
    {
        return this.limbAnimator.getAnimationProgress(tickDelta);
    }

    @Override
    public float getLimbSpeed(float tickDelta)
    {
        return this.limbAnimator.getAmplitude(tickDelta);
    }

    @Override
    public float getLeaningPitch(float tickDelta)
    {
        float current = this.getPlayerAnimationState().leaningPitch();

        return MathHelper.lerp(tickDelta, this.previousAnimation == null ? current : this.previousAnimation.leaningPitch(), current);
    }

    @Override
    public boolean isTouchingWater()
    {
        return this.getPlayerAnimationState().has(PlayerAnimationState.TOUCHING_WATER);
    }

    @Override
    public EntityPose getEntityPose()
    {
        return this.playerAnimation == null && this.sneaking ? EntityPose.CROUCHING : PlayerAnimationAdapter.getPose(this.getPlayerAnimationState());
    }

    @Override
    public int getRoll()
    {
        return this.getPlayerAnimationState().flightTicks();
    }

    @Override
    public boolean isFallFlying()
    {
        return this.getPlayerAnimationState().isFlying();
    }

    @Override
    public void setFallFlying(boolean fallFlying)
    {
    }

    @Override
    public Vec3d getRotationVec(float transition)
    {
        return Vec3d.fromPolar(MathHelper.lerp(transition, this.prevPitch, this.pitch), MathHelper.lerpAngleDegrees(transition, this.prevYaw, this.yaw));
    }

    @Override
    public Vec3d lerpVelocity(float transition)
    {
        return this.previousVelocity.lerp(this.velocity, transition);
    }

    @Override
    public boolean isUsingRiptide()
    {
        return this.getPlayerAnimationState().has(PlayerAnimationState.RIPTIDE);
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
