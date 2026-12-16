package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.film.pov.PovClientText;
import mchorse.bbs_mod.film.replays.pov.PovRecording;
import mchorse.bbs_mod.film.replays.pov.actions.PovGuiClip;
import mchorse.bbs_mod.mixin.client.MouseAccessor;
import mchorse.bbs_mod.mixin.client.PovGameModeScreenAccessor;
import mchorse.bbs_mod.mixin.client.PovScreenHandlerAccessor;
import mchorse.bbs_mod.utils.clips.Clips;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.debug.GameModeSwitcherScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.BookSignScreen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.HorseInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.LecternScreen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;

import java.util.List;

/** Take-owned native GUI capture. Unknown handlers are not silently serialized as an inventory. */
public final class PovGuiCapture
{
    private final Clips data;
    private Screen screen;
    private PovGuiClip clip;

    public static String type(Screen screen)
    {
        if (screen instanceof GameModeSwitcherScreen)
        {
            return "minecraft:game_mode";
        }
        if (screen instanceof HorseInventoryScreen)
        {
            return "minecraft:horse";
        }
        if (screen instanceof LecternScreen)
        {
            return "minecraft:lectern";
        }
        if (screen instanceof BookViewScreen)
        {
            return "minecraft:book";
        }
        if (screen instanceof BookEditScreen || screen instanceof BookSignScreen)
        {
            return "minecraft:book_edit";
        }
        if (screen instanceof CreativeModeInventoryScreen)
        {
            return "minecraft:creative_inventory";
        }
        if (screen instanceof InventoryScreen)
        {
            return "minecraft:inventory";
        }
        try
        {
            Identifier id = screen instanceof AbstractContainerScreen<?> handled ? BuiltInRegistries.MENU.getKey(handled.getMenu().getType()) : null;
            return id != null && id.getNamespace().equals("minecraft") ? id.toString() : null;
        }
        catch (UnsupportedOperationException ignored)
        {
            return null;
        }
    }

    public PovGuiCapture(Clips data)
    {
        this.data = data;
    }

    public void reset()
    {
        this.screen = null;
        this.clip = null;
    }

    public void capture(Minecraft client, int tick)
    {
        Screen screen = client.gui.screen();
        String type = type(screen);
        if (type == null)
        {
            this.reset();
            return;
        }
        if (this.clip == null || this.screen != screen || this.clip.canvasWidth.get() != screen.width || this.clip.canvasHeight.get() != screen.height)
        {
            this.clip = new PovGuiClip();
            this.clip.type.set(type);
            this.clip.tick.set(tick);
            this.clip.recorded.set(true);
            this.clip.canvasWidth.set(screen.width);
            this.clip.canvasHeight.set(screen.height);
            this.screen = screen;
            this.data.addClip(this.clip);
        }
        int local = tick - this.clip.tick.get();
        this.clip.duration.set(local + 1);
        this.clip.layer.set(this.data.findFreeLayer(this.clip));
        PovRecording.write(this.clip.heading, local, PovClientText.capture(screen.getTitle()));
        PovRecording.write(this.clip.cursorVisible, local, true);
        PovRecording.write(this.clip.cursorX, local, ((MouseAccessor) client.mouseHandler).bbs$getX() / Math.max(1D, client.getWindow().getWidth()));
        PovRecording.write(this.clip.cursorY, local, ((MouseAccessor) client.mouseHandler).bbs$getY() / Math.max(1D, client.getWindow().getHeight()));
        PovRecording.write(this.clip.level, local, client.player.experienceLevel);
        PovRecording.write(this.clip.operator, local, client.player.canUseGameMasterBlocks());
        PovRecording.write(this.clip.creative, local, client.player.getAbilities().instabuild);
        if (screen instanceof MenuAccess<?> provider)
        {
            AbstractContainerMenu handler = provider.getMenu();
            for (int i = 0; i < handler.slots.size(); i++)
            {
                PovRecording.write(this.clip.slot(i).item, local, HotbarClientItems.encode(handler.getSlot(i).getItem()));
            }
            List<DataSlot> properties = ((PovScreenHandlerAccessor) handler).bbs$getProperties();
            for (int i = 0; i < properties.size(); i++)
            {
                PovRecording.write(this.clip.property(i).value, local, properties.get(i).get());
            }
            PovRecording.write(this.clip.carried, local, HotbarClientItems.encode(handler.getCarried()));
        }
        PovGuiBookAdapter.capture(this.clip.book, screen, local);
        if (screen instanceof GameModeSwitcherScreen)
        {
            PovRecording.write(this.clip.mode, local, ((PovGameModeScreenAccessor) screen).bbs$getPovSelectedMode().ordinal());
        }
        PovRecording.write(this.clip.metadata, local, PovGuiMetadata.capture(client, screen));
        PovRecording.write(this.clip.effects, local, PovGuiMetadata.captureEffects(client));
        PovRecording.write(this.clip.animation, local, PovGuiMetadata.captureAnimation(screen));
    }
}
