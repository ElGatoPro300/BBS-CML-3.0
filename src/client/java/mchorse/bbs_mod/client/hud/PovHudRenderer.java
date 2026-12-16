package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.graphics.BbsRenderPipelines;

import mchorse.bbs_mod.camera.clips.hud.HotbarMotion;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.pov.PovHudTracks;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;

import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.vertex.PoseStack;

import java.util.HashMap;
import java.util.Map;

/** Reuses the native HUD snapshot, painter and offscreen surface pipeline. */
public final class PovHudRenderer
{
    public static void render(PoseStack stack, Batcher2D batcher, PovPlaybackFrame frame)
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
            PovOverlayRenderer.render(stack, batcher, frame);
        }

        if (!hud.inventoryVisible.interpolate(tick, false) && hud.crosshair.interpolate(tick, true)
            && (frame.clip() == null || frame.clip().crosshair.get()))
        {
            hud.crosshairSurface.evaluate(tick, 1F);
            HudSurfaceRenderer.render(stack, batcher, Link.bbs("pov_crosshair_surface"), hud.crosshairSurface,
                context -> context.blitSprite(BbsRenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("hud/crosshair"), 0, 0, 15, 15));
        }
        if (frame.hud())
        {
            PovInventoryRenderer.render(stack, batcher, frame);
        }
    }

    private static void renderHotbar(PoseStack stack, Batcher2D batcher, PovPlaybackFrame frame)
    {
        PovHudTracks hud = frame.replay().pov.hud;
        float tick = frame.tick();
        Map<String, MapType> snapshots = new HashMap<>();
        HotbarAnimationSampler animation = new HotbarAnimationSampler(tick, true, offset ->
        {
            float sampleTick = offset == 0 ? tick : Math.max(0F, (float) Math.floor(tick) - offset);
            MapType source = HotbarReplaySource.snapshot(frame.film(), frame.replay().getId(), sampleTick, snapshots);
            return HotbarReplaySource.sampleContent(hud.content, sampleTick, true, source);
        });
        MapType state = animation.state();
        HotbarMotion motion = animation.motion();

        if (!hud.statusBarsVisible.interpolate(tick, true))
        {
            for (String component : new String[] {"health", "armor", "hunger", "air", "experience", "mount_health", "horse_jump", "attack_cooldown"})
            {
                state.putBool("show_" + component, false);
            }
        }

        hud.surface.evaluate(tick, 1F);
        HudSurfaceRenderer.render(stack, batcher, Link.bbs("pov_hud_surface"), hud.surface,
            context -> PovHudTransforms.draw(context, hud.layout.interpolate(tick), () ->
                new HotbarPainter(context, state, tick, motion,
                    (component, draw) -> PovHudTransforms.component(context, hud, component, tick, draw),
                    hud.heartFlash.isEmpty() ? null : hud.heartFlash.interpolate(tick, false),
                    hud.absorptionFlash.isEmpty() ? null : hud.absorptionFlash.interpolate(tick, false)).draw()));
    }

    private PovHudRenderer()
    {}
}
