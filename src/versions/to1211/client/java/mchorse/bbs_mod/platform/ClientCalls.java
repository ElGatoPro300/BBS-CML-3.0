package mchorse.bbs_mod.platform;

import net.fabricmc.fabric.api.event.player.UseItemCallback;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ItemPickupParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.gamerules.GameRules;

/** Small things asked to the client. */
public final class ClientCalls
{
    private ClientCalls()
    {}

    /** Runs something on the next turn of the game. */
    public static void later(Runnable task)
    {
        Minecraft.getInstance().tell(task);
    }

    /** An item that flies to whom picks it up. */
    public static ItemPickupParticle pickup(ClientLevel world, Entity item, Entity target)
    {
        Minecraft client = Minecraft.getInstance();

        return new ItemPickupParticle(client.getEntityRenderDispatcher(), client.renderBuffers(), world, item, target);
    }

    /** Presses or releases the key of the sneak. */
    public static void sneak(LocalPlayer player, boolean sneaking)
    {
        player.input.shiftKeyDown = sneaking;
    }

    /** @param direction 1 for the next slot, -1 for the previous one */
    public static void nextSlot(Player player, int direction)
    {
        player.getInventory().swapPaint(-direction);
    }

    /** @return the rule as the client knows it, or the given one */
    public static boolean gameRule(GameRules.Key<GameRules.BooleanValue> key, boolean fallback)
    {
        ClientLevel world = Minecraft.getInstance().level;

        if (world == null)
        {
            return fallback;
        }

        try
        {
            return world.getGameRules().getBoolean(key);
        }
        catch (Exception e)
        {
            return fallback;
        }
    }

    /** Whether the hand has to be swung after an interaction. */
    public static boolean swings(InteractionResult result)
    {
        return result.shouldSwing();
    }

    /** @return the sound of eating or drinking, or {@code null} */
    public static SoundEvent eatingSound(ItemStack stack, boolean drink)
    {
        return drink ? stack.getDrinkingSound() : stack.getEatingSound();
    }

    /** Listens to the items that are used. */
    public static void onUseItem(ItemUse listener)
    {
        UseItemCallback.EVENT.register((player, world, hand) -> listener.use(player, world, hand) ? InteractionResultHolder.success(player.getItemInHand(hand)) : InteractionResultHolder.pass(player.getItemInHand(hand)));
    }

    public static BookEditScreen book(Player player)
    {
        return new BookEditScreen(player, new ItemStack(Items.WRITABLE_BOOK), InteractionHand.MAIN_HAND);
    }

    public interface ItemUse
    {
        /** @return whether the item was used, and nothing else has to be done with it */
        boolean use(Player player, Level world, InteractionHand hand);
    }

    public static void command(LocalPlayer player, String command)
    {
        player.connection.sendUnsignedCommand(command);
    }

    /** What the client believes that the player can do. */
    public static void setPermission(LocalPlayer player, int level)
    {
        player.setPermissionLevel(level);
    }

    public static boolean isOperator(LocalPlayer player)
    {
        return player.hasPermissions(2);
    }

    public static String gameVersion()
    {
        return SharedConstants.getCurrentVersion().getName();
    }

    /** How much it walked, which moves its hands. */
    public static float walked(AbstractClientPlayer player)
    {
        return player.walkDist;
    }

    public static float bob(AbstractClientPlayer player)
    {
        return player.bob;
    }

    public static void tint(Particle particle, float red, float green, float blue)
    {
        particle.setColor(red, green, blue);
    }

    public static int skyColor(Biome biome)
    {
        return biome.getSkyColor();
    }

    /** Hears again the volume of the game, after it was muted or not. */
    public static void volume(boolean muted)
    {
        Minecraft client = Minecraft.getInstance();

        client.getSoundManager().updateSourceVolume(SoundSource.MASTER, client.options.getSoundSourceVolume(SoundSource.MASTER));
    }

    /** How wide a letter is. */
    public static float advance(FontSet font, int codePoint, boolean bold)
    {
        return font.getGlyphInfo(codePoint, false).getAdvance(bold);
    }

    public static Identifier id(SoundInstance sound)
    {
        return sound.getLocation();
    }
}
