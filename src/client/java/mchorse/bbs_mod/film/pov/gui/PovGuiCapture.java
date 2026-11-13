package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.film.pov.PovClientText;
import mchorse.bbs_mod.film.replays.pov.PovRecording;
import mchorse.bbs_mod.film.replays.pov.actions.PovGuiClip;
import mchorse.bbs_mod.mixin.client.PovScreenHandlerAccessor;
import mchorse.bbs_mod.utils.clips.Clips;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.registry.Registries;
import net.minecraft.screen.Property;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.util.Identifier;

import java.util.List;

/** Take-owned native GUI capture. Unknown handlers are not silently serialized as an inventory. */
public final class PovGuiCapture
{
    private final Clips data;
    private HandledScreen<?> screen;
    private PovGuiClip clip;

    public static String type(HandledScreen<?> screen)
    {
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
            Identifier id = Registries.SCREEN_HANDLER.getId(screen.getScreenHandler().getType());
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
        if (!(client.currentScreen instanceof HandledScreen<?> screen))
        {
            this.reset();
            return;
        }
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
        PovRecording.write(this.clip.operator, local, client.player.hasPermissionLevel(2));
        PovRecording.write(this.clip.creative, local, client.player.getAbilities().creativeMode);
        ScreenHandler handler = screen.getScreenHandler();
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
        PovRecording.write(this.clip.metadata, local, PovGuiMetadata.capture(client, screen));
        PovRecording.write(this.clip.effects, local, PovGuiMetadata.captureEffects(client));
        PovRecording.write(this.clip.animation, local, PovGuiMetadata.captureAnimation(screen));
    }
}
