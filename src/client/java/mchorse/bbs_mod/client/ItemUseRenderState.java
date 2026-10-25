package mchorse.bbs_mod.client;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.mixin.client.LivingEntityItemAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;

/**
 * Pushes the item use recorded in a first person replay onto the local player, so the
 * vanilla hand pass resolves the bow pull, crossbow charge, eating and blocking poses.
 * While it drives the player, the player's own item use ticking and its release are
 * skipped, and the state is cleared as soon as the replay stops using the item.
 */
public final class ItemUseRenderState
{
    private static final int USING_ITEM_FLAG = 1;
    private static final int OFF_HAND_ACTIVE_FLAG = 2;

    private static boolean drivingLocalPlayerUse;

    private ItemUseRenderState()
    {}

    public static boolean isDrivingLocalPlayerUse()
    {
        return drivingLocalPlayerUse;
    }

    /**
     * Called at the start of the end-of-world update, so a replay that stopped using
     * the item this tick releases last tick's driven use instead of leaving it stuck
     */
    public static void beginEndWorldUpdate()
    {
        drivingLocalPlayerUse = false;
    }

    public static void releaseLocalPlayerUse()
    {
        drivingLocalPlayerUse = false;

        ClientPlayerEntity player = MinecraftClient.getInstance().player;

        if (player != null)
        {
            player.clearActiveItem();
            ((LivingEntityItemAccessor) player).bbs$setLivingFlag(USING_ITEM_FLAG, false);
            ((LivingEntityItemAccessor) player).bbs$setLivingFlag(OFF_HAND_ACTIVE_FLAG, false);
        }
    }

    /**
     * Copy the recorded item use of the replay entity onto the local player
     */
    public static void syncLocalPlayer(ClientPlayerEntity player, IEntity source)
    {
        PlayerAnimationState state = source.getPlayerAnimationState();
        Hand hand = state.has(PlayerAnimationState.USING_OFFHAND) ? Hand.OFF_HAND : Hand.MAIN_HAND;
        ItemStack stack = source.getEquipmentStack(hand == Hand.OFF_HAND ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND);

        if (!state.has(PlayerAnimationState.USING_ITEM) || stack.isEmpty())
        {
            return;
        }

        drivingLocalPlayerUse = true;

        /* Never write into the real hotbar: a new copy every tick would also reset the
         * identity based equip pose of the held item renderer */
        ItemStack active = player.getStackInHand(hand);

        if (active.isEmpty() || !ItemStack.areItemsAndComponentsEqual(active, stack))
        {
            active = stack.copy();
        }

        LivingEntityItemAccessor accessor = (LivingEntityItemAccessor) player;

        accessor.setActiveItemStack(active);
        accessor.setItemUseTimeLeft(Math.max(0, stack.getMaxUseTime(player) - state.useTicks()));
        accessor.bbs$setLivingFlag(USING_ITEM_FLAG, true);
        accessor.bbs$setLivingFlag(OFF_HAND_ACTIVE_FLAG, hand == Hand.OFF_HAND);
    }
}
