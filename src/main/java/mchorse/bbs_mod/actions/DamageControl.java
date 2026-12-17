package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.entity.EntitySpawnRequests;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class DamageControl
{
    /** The distance at which a lead breaks in this version of the game. */
    private static final double MAX_LEASH_LENGTH = 12D;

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
        /* Writing a block back can change others (redstone, pistons), and those changes come back here through the
         * chunk mixin: walking by index restores the new entries too, and a position is only captured once, so the
         * list stops growing. Shape updates stay off: they would reshape or break a neighbor that was already put
         * back, which is never captured a second time. */
        for (int i = 0; i < this.blocks.size(); i++)
        {
            BlockCapture block = this.blocks.get(i);

            this.world.setBlock(block.pos, block.lastState, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);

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
                /* A knot made in the meantime goes without its mobs dropping their leads */
                if (entity instanceof LeashFenceKnotEntity knot)
                {
                    this.untie(knot);
                }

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
        /* Players last: whether a lead can be tied again depends on where its holder is now */
        List<Map.Entry<UUID, CompoundTag>> entries = new ArrayList<>(this.changedEntities.entrySet());

        entries.sort(Comparator.comparing((entry) -> entry.getValue().getStringOr("id", "").equals("minecraft:player")));

        for (Map.Entry<UUID, CompoundTag> entry : entries)
        {
            Entity existing = this.world.getEntity(entry.getKey());

            if (existing != null && !existing.isRemoved())
            {
                if (existing instanceof Leashable leashable)
                {
                    leashable.removeLeash();
                    leashable.setLeashData(null);
                }

                ActionEntityData.restore(existing, this.withReachableLead(entry.getValue()));
            }
            else if (!entry.getValue().getStringOr("id", "").equals("minecraft:player"))
            {
                Entity restored = EntityType.loadEntityRecursive(this.withReachableLead(entry.getValue()), this.world, EntitySpawnRequests.LOAD, entity -> entity);

                if (restored != null)
                {
                    this.world.addFreshEntity(restored);
                }
            }
        }

        this.changedEntities.clear();
    }

    private void untie(LeashFenceKnotEntity knot)
    {
        AABB around = knot.getBoundingBox().inflate(MAX_LEASH_LENGTH + 2D);

        for (Mob mob : this.world.getEntitiesOfClass(Mob.class, around, (mob) -> mob.getLeashHolder() == knot))
        {
            mob.removeLeash();
        }
    }

    /**
     * The data without its lead when the one who held it is gone or too far to hold it: the game would tie it again
     * and drop it on the ground. A lead tied to a fence is a place, and stays.
     */
    private CompoundTag withReachableLead(CompoundTag data)
    {
        Tag leash = data.get("leash");
        UUID id = null;

        if (leash instanceof IntArrayTag array && array.getAsIntArray().length == 4)
        {
            id = UUIDUtil.uuidFromIntArray(array.getAsIntArray());
        }
        else if (leash instanceof CompoundTag compound)
        {
            id = compound.getIntArray("UUID").filter((ints) -> ints.length == 4).map(UUIDUtil::uuidFromIntArray).orElse(null);
        }

        /* Tied to a fence, or without a lead */
        if (id == null)
        {
            return data;
        }

        Entity holder = this.world.getEntity(id);
        ListTag pos = data.getListOrEmpty("Pos");

        if (holder != null && holder.position().distanceTo(new Vec3(pos.getDoubleOr(0, 0D), pos.getDoubleOr(1, 0D), pos.getDoubleOr(2, 0D))) <= MAX_LEASH_LENGTH)
        {
            return data;
        }

        CompoundTag copy = data.copy();

        copy.remove("leash");

        return copy;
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
