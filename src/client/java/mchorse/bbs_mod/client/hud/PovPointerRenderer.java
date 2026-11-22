package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.replays.pov.PovCursorMetrics;
import mchorse.bbs_mod.film.replays.pov.PovHudTracks;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import org.joml.Matrix4f;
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
        if (texture == BBSModClient.getTextures().getError() || texture != null && (texture.width < 1 || texture.height < 1))
        {
            texture = null;
        }
        Vector4f crop = style == null || texture == null ? new Vector4f(0F) : style.cursorCrop.interpolate(tick, new Vector4f(0F));
        return new Pointer(texture, PovCursorMetrics.sample(texture == null ? 8 : texture.width, texture == null ? 12 : texture.height, crop, scale));
    }

    public static void draw(GuiGraphicsExtractor context, PovHudTracks style, float tick, int x, int y)
    {
        draw(context, sample(style, tick), x, y);
    }

    public static void draw(GuiGraphicsExtractor context, Pointer pointer, int x, int y)
    {
        PovCursorMetrics size = pointer.metrics();
        if (pointer.texture() != null)
        {
            Matrix4f mat = new Matrix4f().mul(context.pose());
            PovEffectTextures.quad(mat, pointer.texture(), x, y, size.width(), size.height(), 0F,
                size.u(), size.v(), size.uw(), size.vh(), Color.white());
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
