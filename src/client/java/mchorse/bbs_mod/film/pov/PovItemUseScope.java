package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.film.replays.pov.PovHandTracks;
import mchorse.bbs_mod.mixin.client.ClientPlayerEntityAccessor;
import mchorse.bbs_mod.mixin.client.LivingEntityItemAccessor;
import mchorse.bbs_mod.platform.Stacks;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

/** Temporary animation inputs, restored on exit without triggering gameplay item use. */
final class PovItemUseScope implements AutoCloseable
{
    private final LocalPlayer player;
    private final ClientPlayerEntityAccessor client;
    private final LivingEntityItemAccessor living;
    private final boolean using;
    private final InteractionHand hand;
    private final ItemStack item;
    private final int remaining;
    private final HumanoidArm arm;
    private final ItemStack mainItem;
    private final ItemStack offItem;

    static void clearLiveUse(LocalPlayer player)
    {
        ClientPlayerEntityAccessor client = (ClientPlayerEntityAccessor) player;
        LivingEntityItemAccessor living = (LivingEntityItemAccessor) player;
        client.bbs$setPovUsingItem(false);
        client.bbs$setPovActiveHand(InteractionHand.MAIN_HAND);
        living.setActiveItemStack(ItemStack.EMPTY);
        living.setItemUseTimeLeft(0);
    }

    PovItemUseScope(LocalPlayer player)
    {
        this.player = player;
        this.client = (ClientPlayerEntityAccessor) player;
        this.living = (LivingEntityItemAccessor) player;
        this.using = this.client.bbs$isPovUsingItem();
        this.hand = this.client.bbs$getPovActiveHand();
        this.item = player.getUseItem();
        this.remaining = player.getUseItemRemainingTicks();
        this.arm = player.getMainArm();
        this.mainItem = player.getMainHandItem();
        this.offItem = player.getOffhandItem();
    }

    void apply(PovHandTracks tracks, float tick, ItemStack main, ItemStack off)
    {
        int active = tracks.activeHand.interpolate(tick, 0);
        ItemStack item = HotbarClientItems.decode(tracks.activeItem.interpolate(tick, ""));
        boolean using = active != 0 && !item.isEmpty();

        this.player.setMainArm(tracks.leftMainArm.interpolate(tick, this.arm == HumanoidArm.LEFT) ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
        this.player.setItemInHand(InteractionHand.MAIN_HAND, main);
        this.player.setItemInHand(InteractionHand.OFF_HAND, off);
        this.client.bbs$setPovUsingItem(using);
        this.client.bbs$setPovActiveHand(active == 2 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        this.living.setActiveItemStack(item);
        this.living.setItemUseTimeLeft(using ? Math.max(1, Stacks.useDuration(item, this.player) - tracks.useTime.interpolate(tick, 0)) : 0);
    }

    @Override
    public void close()
    {
        this.player.setMainArm(this.arm);
        this.player.setItemInHand(InteractionHand.MAIN_HAND, this.mainItem);
        this.player.setItemInHand(InteractionHand.OFF_HAND, this.offItem);
        this.client.bbs$setPovUsingItem(this.using);
        this.client.bbs$setPovActiveHand(this.hand);
        this.living.setActiveItemStack(this.item);
        this.living.setItemUseTimeLeft(this.remaining);
    }
}
