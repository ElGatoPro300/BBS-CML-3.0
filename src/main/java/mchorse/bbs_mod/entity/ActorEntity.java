package mchorse.bbs_mod.entity;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.film.replays.runtime.ActorPlaybackState;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.entities.PlayerAnimationAdapter;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.network.ServerNetwork;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class ActorEntity extends LivingEntity implements IEntityFormProvider
{
    private static final EntityDataAccessor<CompoundTag> ANIMATION = SynchedEntityData.defineId(ActorEntity.class, ActorAnimationAdapter.registerHandler());

    private boolean despawn;
    private MCEntity entity = new MCEntity(this);
    private Form form;
    private final ActorPlaybackState playbackState = new ActorPlaybackState();
    private final ActorInventory inventory = new ActorInventory();
    private final MobStepSounds mobSteps = new MobStepSounds();
    private boolean replayDriven;
    private boolean replayInteractions;
    private boolean suppressSprintParticles;
    private boolean keepItemsOnRemove;
    private Consumer<Float> damageListener;

    private Map<EquipmentSlot, ItemStack> equipment = new HashMap<>();

    public static AttributeSupplier.Builder createActorAttributes()
    {
        return LivingEntity.createLivingAttributes()
            .add(Attributes.ATTACK_DAMAGE, 1D)
            .add(Attributes.MOVEMENT_SPEED, 0.1D)
            .add(Attributes.ATTACK_SPEED)
            .add(Attributes.LUCK);
    }

    public ActorEntity(EntityType<? extends LivingEntity> entityType, Level world)
    {
        super(entityType, world);
    }

    public MCEntity getWrappingEntity()
    {
        return this.entity;
    }

    public ActorPlaybackState getPlaybackState()
    {
        return this.playbackState;
    }

    public ActorInventory getActorInventory()
    {
        return this.inventory;
    }

    public void setReplayDriven(boolean driven)
    {
        this.replayDriven = driven;
    }

    /**
     * Remove the actor without returning its collected items to the world, for when the
     * Actor option is turned off in the editor.
     */
    public void discardKeepingItems()
    {
        this.keepItemsOnRemove = true;
        this.discard();
    }

    /**
     * Receives the health lost by every hit, so a playback can remember the damage by film tick
     */
    public void setDamageListener(Consumer<Float> listener)
    {
        this.damageListener = listener;
    }

    @Override
    protected void actuallyHurt(ServerLevel world, DamageSource source, float amount)
    {
        float before = this.getHealth();

        super.actuallyHurt(world, source, amount);

        float lost = before - this.getHealth();

        if (lost > 0F && this.damageListener != null)
        {
            this.damageListener.accept(lost);
        }
    }

    public void setSuppressSprintParticles(boolean suppress)
    {
        this.suppressSprintParticles = suppress;
    }

    @Override
    protected void spawnSprintParticle()
    {
        if (!this.suppressSprintParticles)
        {
            super.spawnSprintParticle();
        }
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state)
    {
        if (this.level().isClientSide() || !this.mobSteps.play(this.level(), this.form, this.getX(), this.getY(), this.getZ(), pos, state))
        {
            super.playStepSound(pos, state);
        }
    }

    public void setReplayInteractions(boolean interactions)
    {
        this.replayInteractions = interactions;
    }

    public boolean hasReplayInteractions()
    {
        return this.replayInteractions;
    }

    @Override
    public void travel(Vec3 input)
    {
        if (!this.replayDriven)
        {
            super.travel(input);
        }
    }

    @Override
    public void knockback(double strength, double x, double z, DamageSource damageSource, float factor, boolean isPlayer)
    {
        if (!this.replayDriven)
        {
            super.knockback(strength, x, z, damageSource, factor, isPlayer);
        }
    }

    @Override
    public void knockback(double strength, double x, double z, DamageSource damageSource, float factor)
    {
        if (!this.replayDriven)
        {
            super.knockback(strength, x, z, damageSource, factor);
        }
    }

    @Override
    protected void dropEquipment(ServerLevel world)
    {
        super.dropEquipment(world);
        this.inventory.drop(this, true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder)
    {
        super.defineSynchedData(builder);
        builder.define(ANIMATION, new CompoundTag());
    }

    public void syncPlayerAnimation()
    {
        this.updateAnimationPose();
        this.entityData.set(ANIMATION, ActorAnimationAdapter.capture(this.entity));
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> data)
    {
        super.onSyncedDataUpdated(data);

        if (ANIMATION.equals(data) && this.level().isClientSide() && this.entity != null)
        {
            ActorAnimationAdapter.apply(this.entityData.get(ANIMATION), this.entity);
            this.updateAnimationPose();
        }
    }

    public void updateAnimationPose()
    {
        PlayerAnimationState state = this.entity.getRecordedPlayerAnimationState();

        this.setPose(state == null ? (this.isShiftKeyDown() ? Pose.CROUCHING : Pose.STANDING) : PlayerAnimationAdapter.getPose(state));
    }

    @Override
    public int getEntityId()
    {
        return this.getId();
    }

    @Override
    public Form getForm()
    {
        return this.form;
    }

    @Override
    public void setForm(Form form)
    {
        Form lastForm = this.form;

        this.form = form;

        if (!this.level().isClientSide())
        {
            if (lastForm != null) lastForm.onDemorph(this);
            if (form != null) form.onMorph(this);
        }
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance)
    {
        double d = this.getBoundingBox().getSize();

        if (Double.isNaN(d))
        {
            d = 1D;
        }

        return distance < (d * 256D) * (d * 256D);
    }

    public Iterable<ItemStack> getHandItems()
    {
        return List.of(this.getItemBySlot(EquipmentSlot.MAINHAND), this.getItemBySlot(EquipmentSlot.OFFHAND));
    }

    public Iterable<ItemStack> getArmorItems()
    {
        return List.of(this.getItemBySlot(EquipmentSlot.FEET), this.getItemBySlot(EquipmentSlot.LEGS), this.getItemBySlot(EquipmentSlot.CHEST), this.getItemBySlot(EquipmentSlot.HEAD));
    }

    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot)
    {
        return this.equipment.getOrDefault(slot, ItemStack.EMPTY);
    }

    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack)
    {
        this.equipment.put(slot, stack == null ? ItemStack.EMPTY : stack.copy());
    }

    @Override
    public HumanoidArm getMainArm()
    {
        PlayerAnimationState state = this.entity.getRecordedPlayerAnimationState();

        return state != null && state.has(PlayerAnimationState.LEFT_HANDED) ? HumanoidArm.LEFT : HumanoidArm.RIGHT;
    }

    @Override
    public void tick()
    {
        float yaw = this.getYRot();
        float pitch = this.getXRot();
        float headYaw = this.yHeadRot;
        float bodyYaw = this.yBodyRot;

        super.tick();

        if (this.replayDriven)
        {
            this.setYRot(yaw);
            this.setXRot(pitch);
            this.yHeadRot = headYaw;
            this.yBodyRot = bodyYaw;
            this.updateAnimationPose();
        }

        this.updateSwingTime();

        if (this.form != null)
        {
            this.form.update(this.entity);
        }

        if (this.level().isClientSide())
        {
            return;
        }

        this.inventory.pickup(this);
    }

    @Override
    public void remove(RemovalReason reason)
    {
        if (this.inventory != null && reason != RemovalReason.KILLED && !this.keepItemsOnRemove)
        {
            this.inventory.drop(this, false);
        }

        super.remove(reason);
    }

    @Override
    public void checkDespawn()
    {
        super.checkDespawn();

        if (this.despawn)
        {
            this.discard();
        }
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player)
    {
        super.startSeenByPlayer(player);

        ServerNetwork.sendEntityForm(player, this);
    }

    @Override
    public void readAdditionalSaveData(ValueInput view)
    {
        super.readAdditionalSaveData(view);

        this.despawn = view.getBooleanOr("despawn", false);
    }

    @Override
    public void addAdditionalSaveData(ValueOutput view)
    {
        super.addAdditionalSaveData(view);

        view.putBoolean("despawn", true);
    }

    @Override
    public CommandSourceStack createCommandSourceStackForNameResolution(ServerLevel world)
    {
        return super.createCommandSourceStackForNameResolution(world).withPermission(PermissionSet.ALL_PERMISSIONS);
    }
}
