package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.pov.PovOverlayTracks;
import mchorse.bbs_mod.film.replays.pov.PovTrackSampling;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.ColorHelper;

/** Draw-time sampling of replay overlays; never installs real player effects or boss bars. */
public final class PovOverlayRenderer
{
    public static void render(MatrixStack matrices, Batcher2D batcher, PovPlaybackFrame frame)
    {
        PovOverlayTracks tracks = frame.replay().pov.overlays;
        float tick = frame.tick();
        if (tracks.effects.getList().stream().anyMatch(effect -> !effect.expired(tick)))
        {
            tracks.effectSurface.evaluate(tick, 1F);
            HudSurfaceRenderer.render(matrices, batcher, Link.bbs("pov_effects_surface"), tracks.effectSurface,
                context -> effects(context, tracks, tick));
        }
        if (tracks.bosses.getList().stream().anyMatch(boss -> boss.active(tick)))
        {
            tracks.bossSurface.evaluate(tick, 1F);
            HudSurfaceRenderer.render(matrices, batcher, Link.bbs("pov_bosses_surface"), tracks.bossSurface,
                context -> bosses(context, tracks, tick));
        }
    }

    private static void effects(DrawContext context, PovOverlayTracks tracks, float tick)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        int count = 0;
        for (PovOverlayTracks.Effect effect : tracks.effects.getList())
        {
            Identifier id = Identifier.tryParse(effect.source.get());
            if (effect.expired(tick) || !PovTrackSampling.held(effect.icon, tick, true) || id == null)
            {
                continue;
            }
            int index = count++;
            Registries.STATUS_EFFECT.getEntry(id).ifPresent(entry ->
            {
                int x = 225 - index % 10 * 25;
                int y = index / 10 * 26;
                context.drawGuiTexture(RenderLayer::getGuiTextured, Identifier.ofVanilla(PovTrackSampling.held(effect.ambient, tick, false)
                    ? "hud/effect_background_ambient" : "hud/effect_background"), x, y, 24, 24);
                float remaining = PovTrackSampling.timer(effect.duration, tick, true);
                float alpha = PovTrackSampling.held(effect.duration, tick, 0) < 0 || remaining > 200F ? 1F
                    : (float) Math.min(1D, 0.25D + remaining / 200D + Math.cos(remaining * Math.PI / 5D) * 0.25D);
                context.drawSpriteStretched(RenderLayer::getGuiTextured,
                    client.getStatusEffectSpriteManager().getSprite(entry), x + 3, y + 3, 18, 18,
                    ColorHelper.getWhite(Math.max(0F, alpha)));
                context.draw();
            });
        }
    }

    private static void bosses(DrawContext context, PovOverlayTracks tracks, float tick)
    {
        int count = 0;
        for (PovOverlayTracks.Boss boss : tracks.bosses.getList())
        {
            if (!boss.active(tick) || count >= 9)
            {
                continue;
            }
            context.getMatrices().push();
            try
            {
                context.getMatrices().translate(0F, count++ * 24F, 0F);
                BossBarRenderer.draw(context, boss.content.sample(tick, true));
            }
            finally
            {
                context.getMatrices().pop();
            }
        }
    }

    private PovOverlayRenderer()
    {}
}
