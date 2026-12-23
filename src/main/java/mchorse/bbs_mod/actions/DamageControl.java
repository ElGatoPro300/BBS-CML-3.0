package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSSettings;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.Leashable;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.decoration.LeashKnotEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.VehicleEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtDouble;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtFloat;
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
    /** Where the living entities and the vehicles were at the start, and on what: one is only saved when something happens to it, and by then it can be somewhere else. */
    private final Map<UUID, Place> places = new HashMap<>();

    private ServerWorld world;

    public int nested;
    public boolean enable;

    public DamageControl(ServerWorld world)
    {
        this.world = world;
        this.enable = BBSSettings.damageControl.get();
        this.rememberPlaces();
    }

    /** Takes where the entities are now as the place they go back to, for the ones that are saved from now on: a take starts. */
    public void rememberPlaces()
    {
        this.places.clear();

        if (!this.enable)
        {
            return;
        }

        for (Entity entity : this.world.iterateEntities())
        {
            if (entity instanceof LivingEntity || entity instanceof VehicleEntity)
            {
                this.rememberPlace(entity);
            }
        }
    }

    /** A player has none: it is where the person who plays wants. */
    private void rememberPlace(Entity entity)
    {
        if (!(entity instanceof PlayerEntity))
        {
            UUID vehicle = entity.hasVehicle() ? entity.getVehicle().getUuid() : null;

            this.places.put(entity.getUuid(), new Place(entity.getEntityPos(), entity.getYaw(), entity.getPitch(), vehicle, this.world.getTime()));
        }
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
        /* Its riders are entities of their own: made again with it, they would be there twice */
        data.remove("Passengers");

        Place place = this.places.get(entity.getUuid());

        if (place != null)
        {
            place.write(data);
        }

        ConversionTimes.rewind(entity, data, place == null ? 1 : (int) Math.max(1L, this.world.getTime() - place.time()));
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

        entries.sort(Comparator.comparing((entry) -> entry.getValue().getString("id", "").equals("minecraft:player")));

        List<Entity> back = new ArrayList<>();

        for (Map.Entry<UUID, NbtCompound> entry : entries)
        {
            Entity existing = this.world.getEntity(entry.getKey());
            Place place = this.places.get(entry.getKey());

            /* The game never takes a death back: one that is dying would stay lying down, so it is made again */
            if (existing instanceof LivingEntity living && living.isDead() && !(existing instanceof PlayerEntity))
            {
                /* A slime splits when it goes while it is dead */
                living.setHealth(1F);
                living.discard();
            }

            if (existing != null && !existing.isRemoved())
            {
                /* It got on something since: it would be taken back to it */
                if (place != null && place.vehicle() == null)
                {
                    existing.stopRiding();
                }

                /* Loading data changes a lead without telling the clients: it is taken off first, the saved one ties itself again */
                if (existing instanceof Leashable leashable)
                {
                    leashable.detachLeashWithoutDrop();
                    leashable.setLeashData(null);
                }

                ActionEntityData.restore(existing, this.withReachableLead(entry.getValue()));

                /* It would walk back to what it was after */
                if (existing instanceof MobEntity mob)
                {
                    mob.setTarget(null);
                    mob.getNavigation().stop();
                }

                back.add(existing);
            }
            else if (!entry.getValue().getString("id", "").equals("minecraft:player"))
            {
                Entity restored = EntityType.loadEntityWithPassengers(this.withReachableLead(entry.getValue()), this.world, SpawnReason.LOAD, entity -> entity);

                if (restored != null)
                {
                    this.world.spawnEntity(restored);
                    back.add(restored);
                }
            }
        }

        this.changedEntities.clear();
        back.forEach(this::mount);
        back.forEach(this::rememberPlace);
    }

    /** Puts an entity back on what it rode at the start, once all of them are back. */
    private void mount(Entity entity)
    {
        Place place = this.places.get(entity.getUuid());
        Entity vehicle = place == null || place.vehicle() == null ? null : this.world.getEntity(place.vehicle());

        if (vehicle != null && entity.getVehicle() != vehicle)
        {
            entity.startRiding(vehicle, true, false);
        }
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

    /**
     * Where an entity stood and looked at.
     *
     * @param vehicle what it rode, {@code null} for nothing
     * @param time    the time of the world then
     */
    private record Place(Vec3d position, float yaw, float pitch, UUID vehicle, long time)
    {
        /** Puts an entity that was saved somewhere else here, standing still. */
        private void write(NbtCompound data)
        {
            NbtList position = new NbtList();
            NbtList rotation = new NbtList();
            NbtList motion = new NbtList();

            position.add(NbtDouble.of(this.position.x));
            position.add(NbtDouble.of(this.position.y));
            position.add(NbtDouble.of(this.position.z));
            rotation.add(NbtFloat.of(this.yaw));
            rotation.add(NbtFloat.of(this.pitch));

            for (int i = 0; i < 3; i++)
            {
                motion.add(NbtDouble.of(0D));
            }

            data.put("Pos", position);
            data.put("Rotation", rotation);
            data.put("Motion", motion);
            data.putFloat("FallDistance", 0F);
        }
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
