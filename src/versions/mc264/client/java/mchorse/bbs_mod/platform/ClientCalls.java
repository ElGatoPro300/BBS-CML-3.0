package mchorse.bbs_mod.platform;

import net.fabricmc.fabric.api.event.player.UseItemCallback;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ScrollWheelHandler;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ItemPickupParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.ARGB;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;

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

        return new ItemPickupParticle(world, client.getEntityRenderDispatcher().extractEntity(item, 1F), target, item.getDeltaMovement());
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

        inventory.setSelectedSlot(ScrollWheelHandler.getNextScrollWheelSelection(-direction, inventory.getSelectedSlot(), Inventory.getSelectionSize()));
    }

    /** Whether the hand has to be swung after an interaction. */
    public static boolean swings(InteractionResult result)
    {
        return result instanceof InteractionResult.Success success && success.swingSource() == InteractionResult.SwingSource.PREDICTED;
    }

    /** @return the sound of eating or drinking, or {@code null} */
    public static SoundEvent eatingSound(ItemStack stack, boolean drink)
    {
        Consumable consumable = stack.get(DataComponents.CONSUMABLE);

        return consumable == null ? null : consumable.sound().map(Holder::value).orElse(null);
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

    public static void command(LocalPlayer player, String command)
    {
        player.connection.sendCommand(command);
    }

    /** The client takes it from what the server says: there is nothing to keep. */
    public static void setPermission(LocalPlayer player, int level)
    {
    }

    public static boolean isOperator(LocalPlayer player)
    {
        return player.canUseGameMasterBlocks();
    }

    public static String gameVersion()
    {
        return SharedConstants.getCurrentVersion().name();
    }

    /** How much it walked, which moves its hands. */
    public static float walked(AbstractClientPlayer player)
    {
        return player.avatarState().getInterpolatedWalkDistance(1F);
    }

    public static float bob(AbstractClientPlayer player)
    {
        return player.avatarState().getInterpolatedBob(1F);
    }

    public static void tint(Particle particle, float red, float green, float blue)
    {
        if (particle instanceof SingleQuadParticle quad)
        {
            quad.setColor(red, green, blue);
        }
    }

    public static int skyColor(Biome biome)
    {
        Vector3fc color = biome.getAttributes().applyModifier(EnvironmentAttributes.SKY_COLOR, new Vector3f(0x78 / 255F, 0xA7 / 255F, 1F));

        return ARGB.colorFromFloat(1F, color.x(), color.y(), color.z());
    }

    /** Hears again the volume of the game, after it was muted or not. */
    public static void volume(boolean muted)
    {
        if (ALC10.alcGetCurrentContext() != 0L)
        {
            AL10.alListenerf(AL10.AL_GAIN, muted ? 0F : 1F);
        }
    }

    /** How wide a letter is. */
    public static float advance(FontSet font, int codePoint, boolean bold)
    {
        return font.source(false).getGlyph(codePoint).info().getAdvance(bold);
    }

    public static Identifier id(SoundInstance sound)
    {
        return sound.getIdentifier();
    }
}
