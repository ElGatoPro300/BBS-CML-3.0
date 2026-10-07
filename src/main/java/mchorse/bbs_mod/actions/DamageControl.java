package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSSettings;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class DamageControl
{
    private List<BlockCapture> blocks = new ArrayList<>();
    private List<Entity> entities = new ArrayList<>();
    private final Map<UUID, NbtCompound> pickedItems = new HashMap<>();
    private final Map<UUID, NbtCompound> changedEntities = new HashMap<>();

    private ServerWorld world;

    public int nested;
    public boolean enable;

    public DamageControl(ServerWorld world)
    {
        this.world = world;
        this.enable = BBSSettings.damageControl.get();
    }

    public void addBlock(BlockPos pos, BlockState state, NbtCompound blockEntity)
    {
        if (!this.enable)
        {
            return;
        }

        for (int i = 0; i < this.blocks.size(); i++)
        {
            BlockCapture blockCapture = this.blocks.get(i);

            if (blockCapture.pos.equals(pos))
            {
                return;
            }
        }

        this.blocks.add(new BlockCapture(new BlockPos(pos), state, blockEntity));
    }

    public void addBlock(BlockPos pos, BlockState state, BlockEntity entity)
    {
        this.addBlock(pos, state, entity == null ? null : entity.createNbtWithIdentifyingData(this.world.getRegistryManager()));
    }

    public void addEntity(Entity entity)
    {
        if (!this.enable || entity.getEntityWorld() != this.world)
        {
            return;
        }

        this.entities.add(entity);
    }

    public void changedEntity(Entity entity)
    {
        if (!this.enable || entity.getEntityWorld() != this.world || this.entities.contains(entity)
            || this.changedEntities.containsKey(entity.getUuid()))
        {
            return;
        }

        NbtCompound data = ActionEntityData.capture(entity);
        data.putString("id", EntityType.getId(entity.getType()).toString());
        this.changedEntities.put(entity.getUuid(), data);
    }

    public void restore()
    {
        for (BlockCapture block : this.blocks)
        {
            this.world.setBlockState(block.pos, block.lastState, 2);

            if (block.blockEntity != null)
            {
                BlockEntity blockEntity = BlockEntity.createFromNbt(block.pos, block.lastState, block.blockEntity, this.world.getRegistryManager());

                this.world.addBlockEntity(blockEntity);
            }
        }

        /* Removing actors can append inventory drops to this capture. Restore those as well. */
        for (int i = 0; i < this.entities.size(); i++)
        {
            Entity entity = this.entities.get(i);

            if (!entity.isRemoved())
            {
                entity.remove(Entity.RemovalReason.DISCARDED);
            }
        }

        for (Map.Entry<UUID, NbtCompound> entry : this.pickedItems.entrySet())
        {
            Entity existing = this.world.getEntity(entry.getKey());

            if (existing != null && !existing.isRemoved())
            {
                ActionEntityData.restore(existing, entry.getValue());
            }
            else
            {
                Entity restored = EntityType.loadEntityWithPassengers(entry.getValue(), this.world, SpawnReason.LOAD, entity -> entity);

                if (restored != null)
                {
                    this.world.spawnEntity(restored);
                }
            }
        }

        this.restoreChangedEntities();
        this.blocks.clear();
        this.entities.clear();
        this.pickedItems.clear();
    }

    private void restoreChangedEntities()
    {
        for (Map.Entry<UUID, NbtCompound> entry : this.changedEntities.entrySet())
        {
            Entity existing = this.world.getEntity(entry.getKey());

            if (existing != null && !existing.isRemoved())
            {
                ActionEntityData.restore(existing, entry.getValue());
            }
            else if (!entry.getValue().getString("id", "").equals("minecraft:player"))
            {
                Entity restored = EntityType.loadEntityWithPassengers(entry.getValue(), this.world, SpawnReason.LOAD, entity -> entity);

                if (restored != null)
                {
                    this.world.spawnEntity(restored);
                }
            }
        }

        this.changedEntities.clear();
    }

    public void pickedUpItem(ItemEntity item)
    {
        if (!this.enable || this.entities.contains(item) || this.pickedItems.containsKey(item.getUuid()))
        {
            return;
        }

        NbtCompound data = ActionEntityData.capture(item);

        data.putString("id", EntityType.getId(item.getType()).toString());
        this.pickedItems.put(item.getUuid(), data);
    }

    private static class BlockCapture
    {
        public BlockPos pos;
        public BlockState lastState;
        public NbtCompound blockEntity;

        public BlockCapture(BlockPos pos, BlockState lastState, NbtCompound blockEntity)
        {
            this.pos = pos;
            this.lastState = lastState;
            this.blockEntity = blockEntity;
        }
    }
}
