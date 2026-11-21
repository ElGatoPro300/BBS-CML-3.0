package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.film.pov.PovClientText;
import mchorse.bbs_mod.film.replays.pov.PovRecording;
import mchorse.bbs_mod.film.replays.pov.actions.PovGuiClip;
import mchorse.bbs_mod.mixin.client.PovGameModeScreenAccessor;
import mchorse.bbs_mod.mixin.client.PovScreenHandlerAccessor;
import mchorse.bbs_mod.utils.clips.Clips;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameModeSwitcherScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.BookEditScreen;
import net.minecraft.client.gui.screen.ingame.BookScreen;
import net.minecraft.client.gui.screen.ingame.BookSigningScreen;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.HorseScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.screen.ingame.LecternScreen;
import net.minecraft.client.gui.screen.ingame.ScreenHandlerProvider;
import net.minecraft.registry.Registries;
import net.minecraft.screen.Property;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.util.Identifier;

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
        if (screen instanceof HorseScreen)
        {
            return "minecraft:horse";
        }
        if (screen instanceof LecternScreen)
        {
            return "minecraft:lectern";
        }
        if (screen instanceof BookScreen)
        {
            return "minecraft:book";
        }
        if (screen instanceof BookEditScreen || screen instanceof BookSigningScreen)
        {
            return "minecraft:book_edit";
        }
        if (screen instanceof CreativeInventoryScreen)
        {
            return "minecraft:creative_inventory";
        }
        if (screen instanceof InventoryScreen)
        {
            return "minecraft:inventory";
        }
        try
        {
            Identifier id = screen instanceof HandledScreen<?> handled ? Registries.SCREEN_HANDLER.getId(handled.getScreenHandler().getType()) : null;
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

    public void capture(MinecraftClient client, int tick)
    {
        Screen screen = client.currentScreen;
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
        PovRecording.write(this.clip.cursorX, local, client.mouse.getX() / Math.max(1D, client.getWindow().getWidth()));
        PovRecording.write(this.clip.cursorY, local, client.mouse.getY() / Math.max(1D, client.getWindow().getHeight()));
        PovRecording.write(this.clip.level, local, client.player.experienceLevel);
        PovRecording.write(this.clip.operator, local, client.player.isCreativeLevelTwoOp());
        PovRecording.write(this.clip.creative, local, client.player.getAbilities().creativeMode);
        if (screen instanceof ScreenHandlerProvider<?> provider)
        {
            ScreenHandler handler = provider.getScreenHandler();
            for (int i = 0; i < handler.slots.size(); i++)
            {
                PovRecording.write(this.clip.slot(i).item, local, HotbarClientItems.encode(handler.getSlot(i).getStack()));
            }
            List<Property> properties = ((PovScreenHandlerAccessor) handler).bbs$getPovProperties();
            for (int i = 0; i < properties.size(); i++)
            {
                PovRecording.write(this.clip.property(i).value, local, properties.get(i).get());
            }
            PovRecording.write(this.clip.carried, local, HotbarClientItems.encode(handler.getCursorStack()));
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
