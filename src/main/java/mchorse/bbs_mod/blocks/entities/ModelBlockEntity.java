package mchorse.bbs_mod.blocks.entities;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.api.events.ModelBlockEntityUpdateCallback;
import mchorse.bbs_mod.blocks.ModelBlock;
import mchorse.bbs_mod.collab.behaviors.BehaviorLogManager;
import mchorse.bbs_mod.collab.behaviors.BehaviorType;
import mchorse.bbs_mod.collab.behaviors.ModelBlockTracker;
import mchorse.bbs_mod.collab.network.ModelBlockPacketGuard;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LightForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.structure.ModelBlockSolidCollisions;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper.WrapperLookup;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.UUID;

public class ModelBlockEntity extends BlockEntity
{
    private ModelProperties properties = new ModelProperties();
    private IEntity entity = new StubEntity();

    private float lastYaw = Float.NaN;
    private float currentYaw = Float.NaN;
    private int lastLightLevel = -1;

    public ModelBlockEntity(BlockPos pos, BlockState state)
    {
        super(BBSMod.MODEL_BLOCK_ENTITY, pos, state);
    }

    public String getName()
    {
        BlockPos pos = this.getPos();
        Form form = this.getProperties().getForm();
        String s = "(" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")";

        if (form != null)
        {
            s += " " + form.getDisplayName();
        }

        return s;
    }

    public ModelProperties getProperties()
    {
        return this.properties;
    }

    public IEntity getEntity()
    {
        return this.entity;
    }

    public void setLookYaw(float yaw)
    {
        this.lastYaw = yaw;
        this.currentYaw = yaw;
    }

    public float updateLookYawContinuous(float yaw)
    {
        if (Float.isNaN(this.currentYaw))
        {
            this.setLookYaw(yaw);

            return this.currentYaw;
        }

        float diff = yaw - this.lastYaw;

        while (diff > Math.PI) diff -= (float) (Math.PI * 2);
        while (diff < -Math.PI) diff += (float) (Math.PI * 2);

        this.currentYaw += diff;
        this.lastYaw = yaw;

        return this.currentYaw;
    }

    public void resetLookYaw()
    {
        this.lastYaw = this.currentYaw = Float.NaN;
    }

    public void snapLookYawToBase(float lastYaw, float currentYaw)
    {
        this.lastYaw = lastYaw;
        this.currentYaw = currentYaw;
    }

    public void tick(World world, BlockPos pos, BlockState state)
    {
        ModelBlockEntityUpdateCallback.EVENT.invoker().update(this);

        this.entity.update();
        this.entity.setWorld(world);
        this.properties.update(this.entity);
        ModelBlockSolidCollisions.updateRegistration(this);
    }

    /** Keeps the light of the block state in step with the properties and the form (a block form that emits light wins). */
    public void tickServer(World world, BlockPos pos, BlockState state)
    {
        int target = this.properties.getLightLevel();

        if (this.properties.getForm() instanceof LightForm lightForm)
        {
            target = lightForm.getEmittedLevel();
        }
        else if (this.properties.getForm() instanceof BlockForm blockForm && blockForm.emitLight.get())
        {
            BlockState formState = blockForm.blockState.get();

            if (formState != null && formState.getLuminance() > 0)
            {
                target = Math.min(formState.getLuminance(), blockForm.lightIntensity.get());
            }
        }

        target = Math.max(0, Math.min(15, target));

        if (target != this.lastLightLevel && state.contains(ModelBlock.LIGHT_LEVEL))
        {
            this.lastLightLevel = target;
            world.setBlockState(pos, state.with(ModelBlock.LIGHT_LEVEL, target), Block.NOTIFY_LISTENERS);
        }
    }

    @Nullable
    @Override
    public Packet<ClientPlayPacketListener> toUpdatePacket()
    {
        if (ModelBlockPacketGuard.isOversized(this))
        {
            return null;
        }

        return BlockEntityUpdateS2CPacket.create(this);
    }

    @Override
    public NbtCompound toInitialChunkDataNbt(WrapperLookup registryLookup)
    {
        return this.createNbtWithId(registryLookup);
    }

    @Override
    protected void writeNbt(NbtCompound nbt, WrapperLookup registryLookup)
    {
        super.writeNbt(nbt, registryLookup);

        /* Chunk threads have no registries of their own: without the lookup the stacks of the slots encode as empty. */
        BBSMod.runWithRegistryManager(registryLookup, () ->
        {
            MapType data = this.properties.toData(registryLookup);

            DataStorageUtils.writeToNbtCompound(nbt, "Properties", data);
        });
    }

    @Override
    public void readNbt(NbtCompound nbt, WrapperLookup registryLookup)
    {
        super.readNbt(nbt, registryLookup);

        BaseType baseType = DataStorageUtils.readFromNbtCompound(nbt, "Properties");

        if (baseType instanceof MapType mapType)
        {
            BBSMod.runWithRegistryManager(registryLookup, () -> this.properties.fromData(mapType, registryLookup));
            ModelBlockSolidCollisions.updateRegistration(this);
        }
    }

    public void updateForm(MapType data, World world)
    {
        WrapperLookup registries = world != null ? world.getRegistryManager() : null;

        BBSMod.runWithRegistryManager(registries, () -> this.properties.fromData(data, registries));

        BlockPos pos = this.getPos();
        BlockState blockState = world.getBlockState(pos);

        world.updateListeners(pos, blockState, blockState, Block.NOTIFY_LISTENERS);
        world.markDirty(pos);
        ModelBlockSolidCollisions.updateRegistration(this);

        this.recordModelBlockEdit(world, pos);
    }

    private void recordModelBlockEdit(World world, BlockPos pos)
    {
        if (world == null || world.isClient() || world.getServer() == null)
        {
            return;
        }

        UUID playerId = ModelBlockTracker.take(pos);

        if (playerId == null)
        {
            return;
        }

        Form form = this.getProperties().getForm();

        if (!(form instanceof ModelForm modelForm))
        {
            return;
        }

        String modelId = modelForm.model.get();

        if (modelId == null || modelId.isEmpty())
        {
            return;
        }

        ServerPlayerEntity player = world.getServer().getPlayerManager().getPlayer(playerId);

        if (player != null)
        {
            BehaviorLogManager.record(
                player,
                BehaviorType.EDIT.id,
                BehaviorType.SUB_EDIT_MODEL_BLOCK,
                modelId,
                Collections.singletonList(modelId),
                Collections.singletonMap("pos", pos.getX() + " " + pos.getY() + " " + pos.getZ())
            );
        }
    }

    @Override
    public void markRemoved()
    {
        ModelBlockSolidCollisions.unregister(this);
        super.markRemoved();
    }
}
