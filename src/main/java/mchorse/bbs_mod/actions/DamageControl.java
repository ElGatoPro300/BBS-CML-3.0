package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSSettings;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.Leashable;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.decoration.LeashKnotEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIntArray;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Uuids;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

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
        /* Writing a block back can change others (redstone, pistons), and those changes come back here through the
         * chunk mixin: walking by index restores the new entries too, and a position is only captured once, so the
         * list stops growing. Shape updates stay off: they would reshape or break a neighbor that was already put
         * back, which is never captured a second time. */
        for (int i = 0; i < this.blocks.size(); i++)
        {
            BlockCapture block = this.blocks.get(i);

            this.world.setBlockState(block.pos, block.lastState, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);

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
                /* A knot made in the meantime goes without its mobs dropping their leads */
                if (entity instanceof LeashKnotEntity knot)
                {
                    this.untie(knot);
                }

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
        /* Players last: whether a lead can be tied again depends on where its holder is now */
        List<Map.Entry<UUID, NbtCompound>> entries = new ArrayList<>(this.changedEntities.entrySet());

        entries.sort(Comparator.comparing((entry) -> entry.getValue().getString("id").equals("minecraft:player")));

        for (Map.Entry<UUID, NbtCompound> entry : entries)
        {
            Entity existing = this.world.getEntity(entry.getKey());

            if (existing != null && !existing.isRemoved())
            {
                if (existing instanceof Leashable leashable)
                {
                    leashable.detachLeashWithoutDrop();
                    leashable.setLeashData(null);
                }

                ActionEntityData.restore(existing, this.withReachableLead(entry.getValue()));
            }
            else if (!entry.getValue().getString("id", "").equals("minecraft:player"))
            {
                Entity restored = EntityType.loadEntityWithPassengers(this.withReachableLead(entry.getValue()), this.world, SpawnReason.LOAD, entity -> entity);

                if (restored != null)
                {
                    this.world.spawnEntity(restored);
                }
            }
        }

        this.changedEntities.clear();
    }

    private void untie(LeashKnotEntity knot)
    {
        Box around = knot.getBoundingBox().expand(MAX_LEASH_LENGTH + 2D);

        for (MobEntity mob : this.world.getEntitiesByClass(MobEntity.class, around, (mob) -> mob.getLeashHolder() == knot))
        {
            mob.detachLeashWithoutDrop();
        }
    }

    /**
     * The data without its lead when the one who held it is gone or too far to hold it: the game would tie it again
     * and drop it on the ground. A lead tied to a fence is a place, and stays.
     */
    private NbtCompound withReachableLead(NbtCompound data)
    {
        NbtElement leash = data.get("leash");
        UUID id = null;

        if (leash instanceof NbtIntArray array && array.getIntArray().length == 4)
        {
            id = Uuids.toUuid(array.getIntArray());
        }
        else if (leash instanceof NbtCompound compound)
        {
            id = compound.getIntArray("UUID").filter((ints) -> ints.length == 4).map(Uuids::toUuid).orElse(null);
        }

        /* Tied to a fence, or without a lead */
        if (id == null)
        {
            return data;
        }

        Entity holder = this.world.getEntity(id);
        NbtList pos = data.getListOrEmpty("Pos");

        if (holder != null && holder.getEntityPos().distanceTo(new Vec3d(pos.getDouble(0, 0D), pos.getDouble(1, 0D), pos.getDouble(2, 0D))) <= MAX_LEASH_LENGTH)
        {
            return data;
        }

        NbtCompound copy = data.copy();

        copy.remove("leash");

        return copy;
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
