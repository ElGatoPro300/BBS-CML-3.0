package mchorse.bbs_mod.entity;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.film.replays.runtime.ActorPlaybackState;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.entities.PlayerAnimationAdapter;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.network.ServerNetwork;

import net.minecraft.block.BlockState;
import net.minecraft.command.permission.PermissionPredicate;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.Arm;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class ActorEntity extends LivingEntity implements IEntityFormProvider
{
    private static final TrackedData<NbtCompound> ANIMATION = DataTracker.registerData(ActorEntity.class, ActorAnimationAdapter.registerHandler());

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

    public static DefaultAttributeContainer.Builder createActorAttributes()
    {
        return LivingEntity.createLivingAttributes()
            .add(EntityAttributes.ATTACK_DAMAGE, 1D)
            .add(EntityAttributes.MOVEMENT_SPEED, 0.1D)
            .add(EntityAttributes.ATTACK_SPEED)
            .add(EntityAttributes.LUCK);
    }

    public ActorEntity(EntityType<? extends LivingEntity> entityType, World world)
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
    protected void applyDamage(ServerWorld world, DamageSource source, float amount)
    {
        float before = this.getHealth();

        super.applyDamage(world, source, amount);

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
    protected void spawnSprintingParticles()
    {
        if (!this.suppressSprintParticles)
        {
            super.spawnSprintingParticles();
        }
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state)
    {
        if (this.getEntityWorld().isClient() || !this.mobSteps.play(this.getEntityWorld(), this.form, this.getX(), this.getY(), this.getZ(), pos, state))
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
    public void travel(Vec3d input)
    {
        if (!this.replayDriven)
        {
            super.travel(input);
        }
    }

    @Override
    public void takeKnockback(double strength, double x, double z)
    {
        if (!this.replayDriven)
        {
            super.takeKnockback(strength, x, z);
        }
    }

    @Override
    protected void dropInventory(ServerWorld world)
    {
        super.dropInventory(world);
        this.inventory.drop(this, true);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder)
    {
        super.initDataTracker(builder);
        builder.add(ANIMATION, new NbtCompound());
    }

    public void syncPlayerAnimation()
    {
        this.updateAnimationPose();
        this.dataTracker.set(ANIMATION, ActorAnimationAdapter.capture(this.entity));
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data)
    {
        super.onTrackedDataSet(data);

        if (ANIMATION.equals(data) && this.getEntityWorld().isClient() && this.entity != null)
        {
            ActorAnimationAdapter.apply(this.dataTracker.get(ANIMATION), this.entity);
            this.updateAnimationPose();
        }
    }

    public void updateAnimationPose()
    {
        PlayerAnimationState state = this.entity.getRecordedPlayerAnimationState();

        this.setPose(state == null ? (this.isSneaking() ? EntityPose.CROUCHING : EntityPose.STANDING) : PlayerAnimationAdapter.getPose(state));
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

        if (!this.getEntityWorld().isClient())
        {
            if (lastForm != null) lastForm.onDemorph(this);
            if (form != null) form.onMorph(this);
        }
    }

    @Override
    public boolean shouldRender(double distance)
    {
        double d = this.getBoundingBox().getAverageSideLength();

        if (Double.isNaN(d))
        {
            d = 1D;
        }

        return distance < (d * 256D) * (d * 256D);
    }

    public Iterable<ItemStack> getHandItems()
    {
        return List.of(this.getEquippedStack(EquipmentSlot.MAINHAND), this.getEquippedStack(EquipmentSlot.OFFHAND));
    }

    public Iterable<ItemStack> getArmorItems()
    {
        return List.of(this.getEquippedStack(EquipmentSlot.FEET), this.getEquippedStack(EquipmentSlot.LEGS), this.getEquippedStack(EquipmentSlot.CHEST), this.getEquippedStack(EquipmentSlot.HEAD));
    }

    @Override
    public ItemStack getEquippedStack(EquipmentSlot slot)
    {
        return this.equipment.getOrDefault(slot, ItemStack.EMPTY);
    }

    @Override
    public void equipStack(EquipmentSlot slot, ItemStack stack)
    {
        this.equipment.put(slot, stack == null ? ItemStack.EMPTY : stack.copy());
    }

    @Override
    public Arm getMainArm()
    {
        PlayerAnimationState state = this.entity.getRecordedPlayerAnimationState();

        return state != null && state.has(PlayerAnimationState.LEFT_HANDED) ? Arm.LEFT : Arm.RIGHT;
    }

    @Override
    public void tick()
    {
        float yaw = this.getYaw();
        float pitch = this.getPitch();
        float headYaw = this.headYaw;
        float bodyYaw = this.bodyYaw;

        super.tick();

        if (this.replayDriven)
        {
            this.setYaw(yaw);
            this.setPitch(pitch);
            this.headYaw = headYaw;
            this.bodyYaw = bodyYaw;
            this.updateAnimationPose();
        }

        this.tickHandSwing();

        if (this.form != null)
        {
            this.form.update(this.entity);
        }

        if (this.getEntityWorld().isClient())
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
    public void onStartedTrackingBy(ServerPlayerEntity player)
    {
        super.onStartedTrackingBy(player);

        ServerNetwork.sendEntityForm(player, this);
    }

    @Override
    public void readCustomData(ReadView view)
    {
        super.readCustomData(view);

        this.despawn = view.getBoolean("despawn", false);
    }

    @Override
    public void writeCustomData(WriteView view)
    {
        super.writeCustomData(view);

        view.putBoolean("despawn", true);
    }

    @Override
    public ServerCommandSource getCommandSource(ServerWorld world)
    {
        return super.getCommandSource(world).withPermissions(PermissionPredicate.ALL);
    }
}
