package mchorse.bbs_mod.entity;

import mchorse.bbs_mod.actions.ItemTransfer;
import mchorse.bbs_mod.platform.EntityActions;
import mchorse.bbs_mod.platform.EntityData;
import mchorse.bbs_mod.platform.GameWorld;
import mchorse.bbs_mod.platform.Stacks;
import mchorse.bbs_mod.platform.Tags;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;

import java.util.EnumMap;
import java.util.Map;

/** Collected inventory and initial equipment ownership are separate from replay display stacks. */
public final class ActorInventory
{
    private final SimpleContainer collected = new SimpleContainer(36);
    private final Map<EquipmentSlot, ItemStack> equipment = new EnumMap<>(EquipmentSlot.class);
    private boolean seeded;

    public SimpleContainer getCollected()
    {
        return this.collected;
    }

    public void seedEquipment(ActorEntity actor)
    {
        if (this.seeded)
        {
            return;
        }

        this.seeded = true;

        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            this.equipment.put(slot, actor.getItemBySlot(slot).copy());
        }
    }

    public void changeSlot(int index, ItemStack before, ItemStack after, boolean force)
    {
        if (index < 36)
        {
            ItemStack owned = this.collected.getItem(index);
            if (force || ItemStack.matches(owned, before))
            {
                this.collected.setItem(index, after.copy());
            }
        }
        else
        {
            EquipmentSlot slot = switch (index)
            {
                case 36 -> EquipmentSlot.FEET;
                case 37 -> EquipmentSlot.LEGS;
                case 38 -> EquipmentSlot.CHEST;
                case 39 -> EquipmentSlot.HEAD;
                default -> EquipmentSlot.OFFHAND;
            };
            if (force || ItemStack.matches(this.equipment.getOrDefault(slot, ItemStack.EMPTY), before))
            {
                this.equipment.put(slot, after.copy());
            }
        }
        if (force)
        {
            this.seeded = true;
            this.equipment.remove(EquipmentSlot.MAINHAND);
        }
    }

    public void pickup(ActorEntity actor)
    {
        if (!(actor.level() instanceof ServerLevel world) || !actor.isAlive() || !actor.hasReplayInteractions())
        {
            return;
        }

        for (ItemEntity item : world.getEntitiesOfClass(ItemEntity.class, actor.getBoundingBox().inflate(1D, 0.5D, 1D), entity -> !entity.isRemoved() && !entity.hasPickUpDelay()))
        {
            this.pickup(actor, item, Integer.MAX_VALUE);
        }

        this.pickupProjectiles(actor, world);
    }

    /**
     * Arrows stuck in the ground go to the collected inventory, like they do for a player.
     * The shooter does not matter: a recorded shot comes from a stand-in player, and the
     * creative-only permission it may carry is for players, not for replay actors.
     */
    private void pickupProjectiles(ActorEntity actor, ServerLevel world)
    {
        for (AbstractArrow arrow : world.getEntitiesOfClass(AbstractArrow.class, actor.getBoundingBox().inflate(1D, 0.5D, 1D),
            entity -> !entity.isRemoved() && entity.pickup != AbstractArrow.Pickup.DISALLOWED && isStuck(entity)))
        {
            ItemStack stack = GameWorld.pickup(arrow).copy();
            int count = stack.getCount();
            ItemStack rest = this.collected.addItem(stack);

            if (rest.getCount() < count)
            {
                actor.take(arrow, 1);
                world.playSound(null, actor.getX(), actor.getY(), actor.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.2F, 1F);
                arrow.discard();
            }
        }
    }

    /** Same condition as the player pickup: stuck in a block and done shaking, read from the saved data */
    private static boolean isStuck(AbstractArrow arrow)
    {
        CompoundTag data = EntityData.saveOwn(arrow);

        return arrow.isNoPhysics() || (Tags.getBoolean(data, "inGround") && Tags.getByte(data, "shake") <= 0);
    }

    public int pickup(ActorEntity actor, ItemEntity item, int amount)
    {
        return ItemTransfer.pickup(actor, item, amount);
    }

    public void finishUse(ActorEntity actor, ItemStack original, ItemStack remaining, ItemStack result)
    {
        int count = original.getCount() - remaining.getCount();

        if (count > 0)
        {
            this.consume(original.copyWithCount(count));
        }

        if (!result.isEmpty() && !Stacks.same(original, result))
        {
            ItemStack overflow = this.collected.addItem(result.copy());

            if (!overflow.isEmpty())
            {
                EntityActions.drop(actor, overflow);
            }
        }
    }

    /** Consume actual ownership when a recorded drop corresponds to an owned stack. */
    public void consume(ItemStack requested)
    {
        int remaining = requested.getCount();

        for (int i = 0; i < this.collected.getContainerSize() && remaining > 0; i++)
        {
            ItemStack stack = this.collected.getItem(i);
            remaining -= this.consume(stack, requested, remaining);
        }

        for (ItemStack stack : this.equipment.values())
        {
            remaining -= this.consume(stack, requested, remaining);
        }
    }

    private int consume(ItemStack stack, ItemStack requested, int amount)
    {
        if (amount <= 0 || !Stacks.same(stack, requested))
        {
            return 0;
        }

        int consumed = Math.min(stack.getCount(), amount);

        stack.shrink(consumed);

        return consumed;
    }

    public void drop(ActorEntity actor, boolean includeEquipment)
    {
        if (actor.level().isClientSide())
        {
            return;
        }

        for (int i = 0; i < this.collected.getContainerSize(); i++)
        {
            ItemStack stack = this.collected.removeItemNoUpdate(i);

            if (!stack.isEmpty())
            {
                EntityActions.drop(actor, stack);
            }
        }

        if (includeEquipment)
        {
            for (ItemStack stack : this.equipment.values())
            {
                if (!stack.isEmpty())
                {
                    EntityActions.drop(actor, stack.copy());
                }
            }

            this.equipment.clear();
        }
    }
}
