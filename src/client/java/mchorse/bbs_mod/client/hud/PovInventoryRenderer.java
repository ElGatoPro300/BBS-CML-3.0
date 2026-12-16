package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.graphics.BbsRenderPipelines;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.pov.PovHudTracks;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import com.mojang.blaze3d.vertex.PoseStack;

/** Recorded slots and carried item are presentation only; no live AbstractContainerMenu is changed. */
public final class PovInventoryRenderer
{
    public static void render(PoseStack matrices, Batcher2D batcher, PovPlaybackFrame frame)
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
            PovPointerRenderer.Pointer pointer = PovPointerRenderer.sample(hud, tick);
            int width = Math.max(32, (int) Math.ceil(pointer.metrics().width()));
            int height = Math.max(32, (int) Math.ceil(pointer.metrics().height()));
            hud.cursorSurface.evaluate(tick, 1F);
            hud.cursorSurface.overlay.width *= width / (float) hud.cursorSurface.nativeWidth;
            hud.cursorSurface.overlay.height *= height / (float) hud.cursorSurface.nativeHeight;
            hud.cursorSurface.overlay.windowX = (float) Math.max(0D, Math.min(1D, hud.cursorX.interpolate(tick, 0.5D)));
            hud.cursorSurface.overlay.windowY = (float) Math.max(0D, Math.min(1D, hud.cursorY.interpolate(tick, 0.5D)));
            HudSurfaceRenderer.render(matrices, batcher, Link.bbs("pov_cursor_surface"), hud.cursorSurface,
                width, height, context -> PovHudTransforms.draw(context, hud.cursorLayout.interpolate(tick), () -> cursor(context, hud, tick, pointer)));
        }
    }

    private static void inventory(GuiGraphicsExtractor context, PovPlaybackFrame frame)
    {
        float tick = frame.tick();
        PovHudTracks hud = frame.replay().pov.hud;
        context.blit(BbsRenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("textures/gui/container/inventory.png"), 0, 0, 0F, 76F, 176, 90, 256, 256);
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

    private static void cursor(GuiGraphicsExtractor context, PovHudTracks hud, float tick, PovPointerRenderer.Pointer pointer)
    {
        item(context, hud.cursorItem.interpolate(tick, ""), 10, 10);
        PovPointerRenderer.draw(context, pointer, 0, 0);
    }

    public static void drawPointer(GuiGraphicsExtractor context, int x, int top)
    {
        PovPointerRenderer.draw(context, null, 0F, x, top);
    }

    private static void item(GuiGraphicsExtractor context, String snapshot, int x, int y)
    {
        ItemStack item = HotbarClientItems.decode(snapshot);
        if (!item.isEmpty())
        {
            context.item(item, x, y);
            context.itemDecorations(Minecraft.getInstance().font, item, x, y);
        }
    }

    private PovInventoryRenderer()
    {}
}
