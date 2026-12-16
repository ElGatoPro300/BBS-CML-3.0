package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.graphics.BbsRenderPipelines;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.replays.pov.PovCursorMetrics;
import mchorse.bbs_mod.film.replays.pov.PovHudTracks;
import mchorse.bbs_mod.graphics.texture.AdoptedTexture;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;

import org.joml.Vector4f;

/** One native pointer style is explicitly shared by HUD, menus and isolated GUI views. */
public final class PovPointerRenderer
{
    public record Pointer(Texture texture, PovCursorMetrics metrics)
    {}

    public static Pointer sample(PovHudTracks style, float tick)
    {
        Link link = style == null ? null : style.cursorTexture.interpolate(tick, null);
        float scale = style == null ? 1F : style.cursorScale.interpolate(tick, 1F);
        Texture texture = link == null ? null : PovEffectTextures.sample(link, tick);
        if (texture != null && texture != BBSModClient.getTextures().getError() && texture.width > 0 && texture.height > 0)
        {
            Vector4f crop = style.cursorCrop.interpolate(tick, new Vector4f(0F));
            return new Pointer(texture, PovCursorMetrics.sample(texture.width, texture.height, crop, scale));
        }

        Icon icon = Icons.CURSOR;
        PovCursorMetrics size = PovCursorMetrics.sample(icon.w, icon.h, new Vector4f(0F), scale);
        PovCursorMetrics atlas = new PovCursorMetrics(icon.x / (float) icon.textureW, icon.y / (float) icon.textureH,
            icon.w / (float) icon.textureW, icon.h / (float) icon.textureH, size.width(), size.height(), size.scale());
        return new Pointer(BBSModClient.getTextures().getTexture(icon.texture), atlas);
    }

    public static void draw(GuiGraphicsExtractor context, PovHudTracks style, float tick, int x, int y)
    {
        draw(context, sample(style, tick), x, y);
    }

    public static void draw(GuiGraphicsExtractor context, Pointer pointer, int x, int y)
    {
        PovCursorMetrics size = pointer.metrics();
        Texture texture = pointer.texture();
        Identifier id = texture == null ? null : AdoptedTexture.identifier(texture);
        if (id != null)
        {
            context.blit(BbsRenderPipelines.GUI_TEXTURED, id, x, y, size.u() * texture.width, size.v() * texture.height,
                Math.max(1, Math.round(size.width())), Math.max(1, Math.round(size.height())),
                Math.max(1, Math.round(size.uw() * texture.width)), Math.max(1, Math.round(size.vh() * texture.height)),
                texture.width, texture.height, -1);
            return;
        }
        context.pose().pushMatrix();
        try
        {
            context.pose().translate(x, y);
            context.pose().scale(size.scale(), size.scale());
            for (int row = 0; row < 12; row++)
            {
                int width = Math.min(row + 1, 8);
                context.fill(0, row, width, row + 1, 0xFF000000);
                if (row > 0 && width > 2)
                {
                    context.fill(1, row, width - 1, row + 1, 0xFFFFFFFF);
                }
            }
        }
        finally
        {
            context.pose().popMatrix();
        }
    }

    private PovPointerRenderer()
    {}
}
