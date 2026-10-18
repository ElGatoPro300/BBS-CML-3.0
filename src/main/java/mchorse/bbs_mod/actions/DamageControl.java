package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.entity.EntitySpawnRequests;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class DamageControl
{
    private List<BlockCapture> blocks = new ArrayList<>();
    private List<Entity> entities = new ArrayList<>();
    private final Map<UUID, CompoundTag> pickedItems = new HashMap<>();
    private final Map<UUID, CompoundTag> changedEntities = new HashMap<>();

    private ServerLevel world;

    public int nested;
    public boolean enable;

    public DamageControl(ServerLevel world)
    {
        this.world = world;
        this.enable = BBSSettings.damageControl.get();
    }

    public void addBlock(BlockPos pos, BlockState state, CompoundTag blockEntity)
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
        this.addBlock(pos, state, entity == null ? null : entity.saveWithFullMetadata(this.world.registryAccess()));
    }

    public void addEntity(Entity entity)
    {
        if (!this.enable || entity.level() != this.world)
        {
            return;
        }

        this.entities.add(entity);
    }

    public void changedEntity(Entity entity)
    {
        if (!this.enable || entity.level() != this.world || this.entities.contains(entity)
            || this.changedEntities.containsKey(entity.getUUID()))
        {
            return;
        }

        CompoundTag data = ActionEntityData.capture(entity);
        data.putString("id", EntityType.getKey(entity.getType()).toString());
        this.changedEntities.put(entity.getUUID(), data);
    }

    public void restore()
    {
        for (BlockCapture block : this.blocks)
        {
            this.world.setBlock(block.pos, block.lastState, 2);

            if (block.blockEntity != null)
            {
                BlockEntity blockEntity = BlockEntity.loadStatic(block.pos, block.lastState, block.blockEntity, this.world.registryAccess());

                this.world.setBlockEntity(blockEntity);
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

        for (Map.Entry<UUID, CompoundTag> entry : this.pickedItems.entrySet())
        {
            Entity existing = this.world.getEntity(entry.getKey());

            if (existing != null && !existing.isRemoved())
            {
                ActionEntityData.restore(existing, entry.getValue());
            }
            else
            {
                Entity restored = EntityType.loadEntityRecursive(entry.getValue(), this.world, EntitySpawnRequests.LOAD, entity -> entity);

                if (restored != null)
                {
                    this.world.addFreshEntity(restored);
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
        for (Map.Entry<UUID, CompoundTag> entry : this.changedEntities.entrySet())
        {
            Entity existing = this.world.getEntity(entry.getKey());

            if (existing != null && !existing.isRemoved())
            {
                ActionEntityData.restore(existing, entry.getValue());
            }
            else if (!entry.getValue().getStringOr("id", "").equals("minecraft:player"))
            {
                Entity restored = EntityType.loadEntityRecursive(entry.getValue(), this.world, EntitySpawnRequests.LOAD, entity -> entity);

                if (restored != null)
                {
                    this.world.addFreshEntity(restored);
                }
            }
        }

        this.changedEntities.clear();
    }

    public void pickedUpItem(ItemEntity item)
    {
        if (!this.enable || this.entities.contains(item) || this.pickedItems.containsKey(item.getUUID()))
        {
            return;
        }

        CompoundTag data = ActionEntityData.capture(item);

        data.putString("id", EntityType.getKey(item.getType()).toString());
        this.pickedItems.put(item.getUUID(), data);
    }

    private static class BlockCapture
    {
        public BlockPos pos;
        public BlockState lastState;
        public CompoundTag blockEntity;

        public BlockCapture(BlockPos pos, BlockState lastState, CompoundTag blockEntity)
        {
            this.pos = pos;
            this.lastState = lastState;
            this.blockEntity = blockEntity;
        }
    }
}
