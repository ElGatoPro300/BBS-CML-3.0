package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.network.ServerNetwork;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;

import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.ItemPickupAnimationS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.stat.Stats;
import net.minecraft.util.Uuids;
import net.minecraft.util.math.Vec3d;

/** A bounded transfer preserves the world entity's identity and uncollected metadata. */
public final class ItemTransfer
{
    private ItemTransfer()
    {}

    public static int pickup(LivingEntity collector, ItemEntity item, int requested)
    {
        return pickup(collector, item, requested, collector.getEntityPos());
    }

    /** @param into where the item is seen to fly when no client knows the collector, as the player of a replay */
    public static int pickup(LivingEntity collector, ItemEntity item, int requested, Vec3d into)
    {
        if (!(collector.getEntityWorld() instanceof ServerWorld world) || !collector.isAlive()
            || ((RecordedWorldItem) item).bbs$isRecorded() || item.isRemoved() || item.cannotPickup() || requested <= 0)
        {
            return 0;
        }

        NbtCompound data = ActionEntityData.capture(item);

        if (data.get("Owner", Uuids.INT_STREAM_CODEC).isPresent() && !data.get("Owner", Uuids.INT_STREAM_CODEC).orElse(null).equals(collector.getUuid()))
        {
            return 0;
        }

        ItemStack original = item.getStack();
        ItemStack offered = original.copyWithCount(Math.min(original.getCount(), requested));
        int count = offered.getCount();
        BBSMod.getActions().pickedUpItem(item);

        if (collector instanceof ActorEntity actor)
        {
            offered = actor.getActorInventory().getCollected().addStack(offered);
        }
        else if (collector instanceof PlayerEntity player)
        {
            player.getInventory().insertStack(offered);
        }
        else
        {
            return 0;
        }

        int taken = count - offered.getCount();

        if (taken > 0)
        {
            if (collector instanceof SuperFakePlayer)
            {
                for (ServerPlayerEntity watcher : PlayerLookup.tracking(item))
                {
                    ServerNetwork.sendItemCollected(watcher, item.getId(), into);
                }
            }
            else
            {
                world.getChunkManager().sendToOtherNearbyPlayers(item, new ItemPickupAnimationS2CPacket(item.getId(), collector.getId(), taken));
            }

            if (collector instanceof PlayerEntity player)
            {
                player.increaseStat(Stats.PICKED_UP.getOrCreateStat(original.getItem()), taken);
                player.triggerItemPickedUpByEntityCriteria(item);
            }

            item.setStack(original.copyWithCount(original.getCount() - taken));

            if (item.getStack().isEmpty())
            {
                item.discard();
            }
        }

        return taken;
    }
}
