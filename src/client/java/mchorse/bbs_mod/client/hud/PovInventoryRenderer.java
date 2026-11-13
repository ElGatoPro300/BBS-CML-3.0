package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.pov.PovHudTracks;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

/** Recorded slots and carried item are presentation only; no live ScreenHandler is changed. */
public final class PovInventoryRenderer
{
    public static void render(MatrixStack matrices, Batcher2D batcher, PovPlaybackFrame frame)
    {
        PovHudTracks hud = frame.replay().pov.hud;
        float tick = frame.tick();
        if (hud.inventoryVisible.interpolate(tick, false) && !PovVisualActionsRenderer.hasScreen(frame))
        {
            hud.inventorySurface.evaluate(tick, 1F);
            HudSurfaceRenderer.render(matrices, batcher, Link.bbs("pov_inventory_surface"), hud.inventorySurface,
                context -> inventory(context, frame));
        }
        if (hud.cursorVisible.interpolate(tick, false) && !PovVisualActionsRenderer.hasScreen(frame))
        {
            hud.cursorSurface.evaluate(tick, 1F);
            hud.cursorSurface.overlay.windowX = (float) Math.max(0D, Math.min(1D, hud.cursorX.interpolate(tick, 0.5D)));
            hud.cursorSurface.overlay.windowY = (float) Math.max(0D, Math.min(1D, hud.cursorY.interpolate(tick, 0.5D)));
            HudSurfaceRenderer.render(matrices, batcher, Link.bbs("pov_cursor_surface"), hud.cursorSurface,
                context -> PovHudTransforms.draw(context, hud.cursorLayout.interpolate(tick), () -> cursor(context, hud, tick)));
        }
    }

    private static void inventory(DrawContext context, PovPlaybackFrame frame)
    {
        float tick = frame.tick();
        PovHudTracks hud = frame.replay().pov.hud;
        context.drawTexture(Identifier.ofVanilla("textures/gui/container/inventory.png"), 0, 0, 0F, 76F, 176, 90, 256, 256);
        for (int i = 0; i < hud.inventory.size(); i++)
        {
            item(context, hud.inventory.get(i).interpolate(tick, ""), 8 + i % 9 * 18, 8 + i / 9 * 18);
        }
        MapType source = HotbarReplaySource.snapshot(frame.film(), frame.replay().getId(), tick, null);
        MapType state = hud.content.sample(tick, true, source);
        for (int i = 0; i < 9; i++)
        {
            item(context, state.getString("slot_" + i), 8 + i * 18, 66);
        }
    }

    private static void cursor(DrawContext context, PovHudTracks hud, float tick)
    {
        drawPointer(context, 0, 0);
        item(context, hud.cursorItem.interpolate(tick, ""), 10, 10);
    }

    public static void drawPointer(DrawContext context, int x, int top)
    {
        for (int y = 0; y < 12; y++)
        {
            int width = Math.min(y + 1, 8);
            context.fill(x, top + y, x + width, top + y + 1, 0xFF000000);
            if (y > 0 && width > 2)
            {
                context.fill(x + 1, top + y, x + width - 1, top + y + 1, 0xFFFFFFFF);
            }
        }
    }

    private static void item(DrawContext context, String snapshot, int x, int y)
    {
        ItemStack item = HotbarClientItems.decode(snapshot);
        if (!item.isEmpty())
        {
            context.drawItem(item, x, y);
            context.drawItemInSlot(MinecraftClient.getInstance().textRenderer, item, x, y);
        }
    }

    private PovInventoryRenderer()
    {}
}
