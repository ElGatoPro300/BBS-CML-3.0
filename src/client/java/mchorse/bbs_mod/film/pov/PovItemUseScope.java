package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.film.replays.pov.PovHandTracks;
import mchorse.bbs_mod.mixin.client.ClientPlayerEntityAccessor;
import mchorse.bbs_mod.mixin.client.LivingEntityItemAccessor;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;

/** Temporary animation inputs, restored on exit without triggering gameplay item use. */
final class PovItemUseScope implements AutoCloseable
{
    private final ClientPlayerEntity player;
    private final ClientPlayerEntityAccessor client;
    private final LivingEntityItemAccessor living;
    private final boolean using;
    private final Hand hand;
    private final ItemStack item;
    private final int remaining;
    private final Arm arm;
    private final ItemStack mainItem;
    private final ItemStack offItem;

    static void clearLiveUse(ClientPlayerEntity player)
    {
        ClientPlayerEntityAccessor client = (ClientPlayerEntityAccessor) player;
        LivingEntityItemAccessor living = (LivingEntityItemAccessor) player;
        client.bbs$setPovUsingItem(false);
        client.bbs$setPovActiveHand(Hand.MAIN_HAND);
        living.setActiveItemStack(ItemStack.EMPTY);
        living.setItemUseTimeLeft(0);
    }

    PovItemUseScope(ClientPlayerEntity player)
    {
        this.player = player;
        this.client = (ClientPlayerEntityAccessor) player;
        this.living = (LivingEntityItemAccessor) player;
        this.using = this.client.bbs$isPovUsingItem();
        this.hand = this.client.bbs$getPovActiveHand();
        this.item = player.getActiveItem();
        this.remaining = player.getItemUseTimeLeft();
        this.arm = player.getMainArm();
        this.mainItem = player.getMainHandStack();
        this.offItem = player.getOffHandStack();
    }

    void apply(PovHandTracks tracks, float tick, ItemStack main, ItemStack off)
    {
        int active = tracks.activeHand.interpolate(tick, 0);
        ItemStack item = HotbarClientItems.decode(tracks.activeItem.interpolate(tick, ""));
        boolean using = active != 0 && !item.isEmpty();

        this.player.setMainArm(tracks.leftMainArm.interpolate(tick, this.arm == Arm.LEFT) ? Arm.LEFT : Arm.RIGHT);
        this.player.setStackInHand(Hand.MAIN_HAND, main);
        this.player.setStackInHand(Hand.OFF_HAND, off);
        this.client.bbs$setPovUsingItem(using);
        this.client.bbs$setPovActiveHand(active == 2 ? Hand.OFF_HAND : Hand.MAIN_HAND);
        this.living.setActiveItemStack(item);
        this.living.setItemUseTimeLeft(using ? Math.max(1, item.getMaxUseTime(this.player) - tracks.useTime.interpolate(tick, 0)) : 0);
    }

    @Override
    public void close()
    {
        this.player.setMainArm(this.arm);
        this.player.setStackInHand(Hand.MAIN_HAND, this.mainItem);
        this.player.setStackInHand(Hand.OFF_HAND, this.offItem);
        this.client.bbs$setPovUsingItem(this.using);
        this.client.bbs$setPovActiveHand(this.hand);
        this.living.setActiveItemStack(this.item);
        this.living.setItemUseTimeLeft(this.remaining);
    }
}
