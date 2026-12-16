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
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LightForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.structure.ModelBlockSolidCollisions;
import mchorse.bbs_mod.forms.utils.FormLightLevel;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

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
        BlockPos pos = this.getBlockPos();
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

    public void tick(Level world, BlockPos pos, BlockState state)
    {
        ModelBlockEntityUpdateCallback.EVENT.invoker().update(this);

        this.entity.update();
        this.entity.setWorld(world);
        this.properties.update(this.entity);
        ModelBlockSolidCollisions.updateRegistration(this);
    }

    /** Keeps the light of the block state in step with the properties and the form (a block form that emits light wins). */
    public void tickServer(Level world, BlockPos pos, BlockState state)
    {
        int formLevel = FormLightLevel.of(this.properties.getForm());
        int target = formLevel > 0 || this.properties.getForm() instanceof LightForm ? formLevel : this.properties.getLightLevel();

        if (target != this.lastLightLevel && state.hasProperty(ModelBlock.LIGHT_LEVEL))
        {
            this.lastLightLevel = target;
            world.setBlock(pos, state.setValue(ModelBlock.LIGHT_LEVEL, target), Block.UPDATE_CLIENTS);
        }
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket()
    {
        if (ModelBlockPacketGuard.isOversized(this))
        {
            return null;
        }

        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderGetter.Provider registryLookup)
    {
        return this.saveWithoutMetadata(registryLookup);
    }

    @Override
    protected void saveAdditional(ValueOutput view)
    {
        super.saveAdditional(view);

        Provider registries = this.level != null ? this.level.registryAccess() : BBSMod.getRegistryManager();

        BBSMod.runWithRegistryManager(registries, () ->
        {
            MapType data = this.properties.toData(registries);
            CompoundTag nbt = new CompoundTag();

            DataStorageUtils.writeToNbtCompound(nbt, "Properties", data);
            view.store("Properties", CompoundTag.CODEC, nbt.getCompoundOrEmpty("Properties"));
        });
    }

    @Override
    public void loadAdditional(ValueInput view)
    {
        super.loadAdditional(view);

        CompoundTag nbt = new CompoundTag();

        view.read("Properties", CompoundTag.CODEC).ifPresent((compound) -> nbt.put("Properties", compound));

        BaseType baseType = DataStorageUtils.readFromNbtCompound(nbt, "Properties");

        if (baseType instanceof MapType mapType)
        {
            Provider registries = view.lookup() instanceof Provider lookup
                ? lookup
                : (this.level != null ? this.level.registryAccess() : BBSMod.getRegistryManager());

            BBSMod.runWithRegistryManager(registries, () -> this.properties.fromData(mapType, registries));
            ModelBlockSolidCollisions.updateRegistration(this);
        }
    }

    public void updateForm(MapType data, Level world)
    {
        Provider registries = world != null ? world.registryAccess() : null;

        BBSMod.runWithRegistryManager(registries, () -> this.properties.fromData(data, registries));

        BlockPos pos = this.getBlockPos();
        BlockState blockState = world.getBlockState(pos);

        world.sendBlockUpdated(pos, blockState, blockState, Block.UPDATE_CLIENTS);
        world.blockEntityChanged(pos);
        ModelBlockSolidCollisions.updateRegistration(this);

        this.recordModelBlockEdit(world, pos);
    }

    private void recordModelBlockEdit(Level world, BlockPos pos)
    {
        if (world == null || world.isClientSide() || world.getServer() == null)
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

        ServerPlayer player = world.getServer().getPlayerList().getPlayer(playerId);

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
    public void setRemoved()
    {
        ModelBlockSolidCollisions.unregister(this);
        super.setRemoved();
    }
}
