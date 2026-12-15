package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.network.ServerNetwork;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;

import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** A bounded transfer preserves the world entity's identity and uncollected metadata. */
public final class ItemTransfer
{
    private ItemTransfer()
    {}

    public static int pickup(LivingEntity collector, ItemEntity item, int requested)
    {
        return pickup(collector, item, requested, collector.position());
    }

    /** @param into where the item is seen to fly when no client knows the collector, as the player of a replay */
    public static int pickup(LivingEntity collector, ItemEntity item, int requested, Vec3 into)
    {
        if (!(collector.level() instanceof ServerLevel world) || !collector.isAlive()
            || ((RecordedWorldItem) item).bbs$isRecorded() || item.isRemoved() || item.hasPickUpDelay() || requested <= 0)
        {
            return 0;
        }

        CompoundTag data = ActionEntityData.capture(item);

        if (data.read("Owner", UUIDUtil.CODEC).isPresent() && !data.read("Owner", UUIDUtil.CODEC).orElse(null).equals(collector.getUUID()))
        {
            return 0;
        }

        ItemStack original = item.getItem();
        ItemStack offered = original.copyWithCount(Math.min(original.getCount(), requested));
        int count = offered.getCount();
        BBSMod.getActions().pickedUpItem(item);

        if (collector instanceof ActorEntity actor)
        {
            offered = actor.getActorInventory().getCollected().addItem(offered);
        }
        else if (collector instanceof Player player)
        {
            player.getInventory().add(offered);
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
                for (ServerPlayer watcher : PlayerLookup.tracking(item))
                {
                    ServerNetwork.sendItemCollected(watcher, item.getId(), into);
                }
            }
            else
            {
                world.getChunkSource().sendToTrackingPlayers(item, new ClientboundTakeItemEntityPacket(item.getId(), collector.getId(), taken));
            }

            if (collector instanceof Player player)
            {
                player.awardStat(Stats.ITEM_PICKED_UP.get(original.getItem()), taken);
                player.onItemPickup(item);
            }

            item.setItem(original.copyWithCount(original.getCount() - taken));

            if (item.getItem().isEmpty())
            {
                item.discard();
            }
        }

        return taken;
    }
}
