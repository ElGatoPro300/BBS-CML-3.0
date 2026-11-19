import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.misc.ScreenCanvas;
import mchorse.bbs_mod.client.hud.PovToastRenderer;
import mchorse.bbs_mod.client.hud.PovVisualActionsRenderer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.pov.PovClientText;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.actions.PovToastClip;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import org.lwjgl.opengl.GL11;

import java.nio.file.Path;

/** Actual action compositor dimensions and colored text beneath the old 32-pixel boundary. */
public final class PovWorldClientCheckToasts
{
    public void steps(int tick) throws Exception
    {
        if (tick != 90 && tick != 170) return;
        MinecraftClient client = MinecraftClient.getInstance();
        Film film = new Film();
        Replay replay = film.replays.addReplay();
        PovToastClip clip = new PovToastClip();
        clip.type.set("system");
        clip.heading.insert(0F, PovClientText.capture(Text.literal("Rich notification fixture").formatted(Formatting.YELLOW)));
        clip.message.insert(0F, PovClientText.capture(Text.literal("Captured red text wraps onto several readable lines without losing its style.\n")
            .formatted(Formatting.RED).append(Text.literal("Final cyan line remains visible below the original card boundary. 中文").formatted(Formatting.AQUA))));
        replay.pov.actions.addClip(clip);
        PovToastRenderer.Card card = PovToastRenderer.measure(clip, 20F);
        PovWorldClientCheck.require(card.height() > 32 && card.message().size() > 2, "Rich notification was trimmed into a single short line");
        UIRenderingContext rendering = new UIRenderingContext(new DrawContext(client, client.getBufferBuilders().getEntityVertexConsumers()));
        PovVisualActionsRenderer.render(new MatrixStack(), rendering.batcher,
            new PovPlaybackFrame(film, replay, null, 20F, null), null);
        Texture texture = BBSModClient.getFramebuffers().framebuffers.get(Link.bbs("pov_toast_surface")).getMainTexture();
        PovWorldClientCheck.require(texture.width == card.width() * 2 && texture.height == card.height() * 2
            && Math.abs(clip.layout.overlay.height - ScreenCanvas.heightPercent(card.height())) < 0.001F,
            "Native action compositor did not allocate/scale the complete notification card");
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try (NativeImage image = new NativeImage(texture.width, texture.height, false))
        {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture.id);
            image.loadFromTextureImage(0, false);
            image.mirrorVertically();
            int red = 0;
            int cyanBelow = 0;
            for (int y = 0; y < image.getHeight(); y++)
            {
                for (int x = 60; x < image.getWidth() - 6; x++)
                {
                    int pixel = image.getColor(x, y);
                    int r = pixel & 255;
                    int g = pixel >> 8 & 255;
                    int b = pixel >> 16 & 255;
                    if (r > 170 && g < 130 && b < 130) red++;
                    if (y > 64 && r < 130 && g > 170 && b > 170) cyanBelow++;
                }
            }
            PovWorldClientCheck.require(red > 20 && cyanBelow > 20, "Rich notification lost native text colors or clipped its final wrapped lines");
            image.writeTo(Path.of(System.getenv("BBS_POV_CHECK_RESULT")).getParent()
                .resolve(tick == 90 ? "toast-long-vanilla.png" : "toast-long-iris.png"));
        }
        finally
        {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
        }
        System.out.println("PASS: actual rich notification composition, wrapped colored text and dynamic card bounds; shaders=" + (tick == 170));
    }
}
