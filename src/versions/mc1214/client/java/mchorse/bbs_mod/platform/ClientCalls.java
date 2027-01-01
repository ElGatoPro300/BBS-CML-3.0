package mchorse.bbs_mod.platform;

import net.fabricmc.fabric.api.event.player.UseItemCallback;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ScrollWheelHandler;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ItemPickupParticle;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;

/** Small things asked to the client. */
public final class ClientCalls
{
    private ClientCalls()
    {}

    /** Runs something on the next turn of the game. */
    public static void later(Runnable task)
    {
        Minecraft.getInstance().schedule(task);
    }

    /** An item that flies to whom picks it up. */
    public static ItemPickupParticle pickup(ClientLevel world, Entity item, Entity target)
    {
        Minecraft client = Minecraft.getInstance();

        return new ItemPickupParticle(client.getEntityRenderDispatcher(), world, item, target);
    }

    /** Presses or releases the key of the sneak. */
    public static void sneak(LocalPlayer player, boolean sneaking)
    {
        if (player.input != null)
        {
            Input keys = player.input.keyPresses != null ? player.input.keyPresses : Input.EMPTY;

            player.input.keyPresses = new Input(keys.forward(), keys.backward(), keys.left(), keys.right(), keys.jump(), sneaking, keys.sprint());
        }
    }

    /** @param direction 1 for the next slot, -1 for the previous one */
    public static void nextSlot(Player player, int direction)
    {
        Inventory inventory = player.getInventory();

        inventory.setSelectedHotbarSlot(ScrollWheelHandler.getNextScrollWheelSelection(-direction, inventory.selected, Inventory.getSelectionSize()));
    }

    /** @return the rule as the client knows it, or the given one */
    public static boolean gameRule(GameRules.Key<GameRules.BooleanValue> key, boolean fallback)
    {
        /* The server does not tell its rules to the clients */
        return fallback;
    }

    /** Whether the hand has to be swung after an interaction. */
    public static boolean swings(InteractionResult result)
    {
        return result instanceof InteractionResult.Success success && success.swingSource() == InteractionResult.SwingSource.CLIENT;
    }

    /** @return the sound of eating or drinking, or {@code null} */
    public static SoundEvent eatingSound(ItemStack stack, boolean drink)
    {
        Consumable consumable = stack.get(DataComponents.CONSUMABLE);

        return consumable == null ? null : consumable.sound().value();
    }

    /** Listens to the items that are used. */
    public static void onUseItem(ItemUse listener)
    {
        UseItemCallback.EVENT.register((player, world, hand) -> listener.use(player, world, hand) ? InteractionResult.SUCCESS : InteractionResult.PASS);
    }

    public static BookEditScreen book(Player player)
    {
        return new BookEditScreen(player, new ItemStack(Items.WRITABLE_BOOK), InteractionHand.MAIN_HAND, WritableBookContent.EMPTY);
    }

    public interface ItemUse
    {
        /** @return whether the item was used, and nothing else has to be done with it */
        boolean use(Player player, Level world, InteractionHand hand);
    }
}
