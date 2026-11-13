package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.pov.PovHudTracks;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/** Reuses the native HUD snapshot, painter and offscreen surface pipeline. */
public final class PovHudRenderer
{
    public static void render(MatrixStack stack, Batcher2D batcher, PovPlaybackFrame frame)
    {
        if (frame == null)
        {
            return;
        }

        PovHudTracks hud = frame.replay().pov.hud;
        float tick = frame.tick();

        if (!hud.visible.interpolate(tick, true))
        {
            return;
        }

        if (frame.hud())
        {
            renderHotbar(stack, batcher, frame);
        }

        if (hud.crosshair.interpolate(tick, true) && (frame.clip() == null || frame.clip().crosshair.get()))
        {
            hud.crosshairSurface.evaluate(tick, 1F);
            HudSurfaceRenderer.render(stack, batcher, Link.bbs("pov_crosshair_surface"), hud.crosshairSurface,
                context -> context.drawGuiTexture(Identifier.ofVanilla("hud/crosshair"), 0, 0, 15, 15));
        }
    }

    private static void renderHotbar(MatrixStack stack, Batcher2D batcher, PovPlaybackFrame frame)
    {
        PovHudTracks hud = frame.replay().pov.hud;
        float tick = frame.tick();
        MapType source = HotbarReplaySource.snapshot(frame.film(), frame.replay().getId(), tick, null);
        MapType state = hud.content.sample(tick, true, source);

        if (!hud.statusBarsVisible.interpolate(tick, true))
        {
            for (String component : new String[] {"health", "armor", "hunger", "air", "experience", "mount_health", "horse_jump", "attack_cooldown"})
            {
                state.putBool("show_" + component, false);
            }
        }

        hud.surface.evaluate(tick, 1F);
        HudSurfaceRenderer.render(stack, batcher, Link.bbs("pov_hud_surface"), hud.surface,
            context -> new HotbarPainter(context, state, tick).draw());
    }

    private PovHudRenderer()
    {}
}
