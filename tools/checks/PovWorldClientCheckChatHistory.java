import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.hud.PovVisualActionsRenderer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatHistory;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.math.MatrixStack;

import org.lwjgl.opengl.GL11;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Actual option-dependent history bounds, imported indicators and scrollbar pixels. */
public final class PovWorldClientCheckChatHistory
{
    public static void verify(boolean iris) throws Exception
    {
        MinecraftClient client = MinecraftClient.getInstance();
        double width = client.options.getChatWidth().getValue();
        double height = client.options.getChatHeightFocused().getValue();
        double background = client.options.getTextBackgroundOpacity().getValue();
        try
        {
            client.options.getChatWidth().setValue(0.25D);
            client.options.getChatHeightFocused().setValue(0.1D);
            client.options.getTextBackgroundOpacity().setValue(0.25D);
            Film film = new Film();
            Replay replay = film.replays.addReplay();
            PovChatClip clip = new PovChatClip();
            clip.focused.insert(0F, true);
            clip.scroll.insert(0F, 999);
            List<PovChatHistory.Line> lines = new ArrayList<>();
            for (int i = 0; i < 30; i++) lines.add(new PovChatHistory.Line("", "Fixture line " + i, 0F, 0xAA55FF));
            clip.history.insert(0F, new PovChatHistory(lines));
            PovChatClip loaded = new PovChatClip();
            loaded.fromData(clip.toData());
            PovWorldClientCheck.require(loaded.history.interpolate(0F).equals(clip.history.interpolate(0F)), "Native history lost imported indicator colors");
            replay.pov.actions.addClip(clip);
            UIRenderingContext rendering = new UIRenderingContext(new DrawContext(client, client.getBufferBuilders().getEntityVertexConsumers()));
            PovVisualActionsRenderer.render(new MatrixStack(), rendering.batcher, new PovPlaybackFrame(film, replay, null, 20F, null), null);
            Texture texture = BBSModClient.getFramebuffers().framebuffers.get(Link.bbs("pov_chat_surface")).getMainTexture();
            try (RenderPassState state = new RenderPassState(); NativeImage image = new NativeImage(texture.width, texture.height, false))
            {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture.id);
                image.loadFromTextureImage(0, false);
                image.mirrorVertically();
                int tags = 0;
                int scrollbar = 0;
                for (int y = 0; y < image.getHeight() - 40; y++)
                {
                    for (int x = 0; x < image.getWidth(); x++)
                    {
                        int pixel = image.getColor(x, y);
                        if ((pixel & 0xFFFFFF) == 0xFF55AA && pixel >>> 24 == 255) tags++;
                        if ((pixel & 0xFFFFFF) == 0x6D4D4A && pixel >>> 24 == 255) scrollbar++;
                    }
                }
                int outside = image.getColor(234, 280) >>> 24;
                int alpha = image.getColor(216, 278) >>> 24;
                PovWorldClientCheck.require(tags == 288 && scrollbar > 0 && outside == 0 && alpha >= 62 && alpha <= 65,
                    "Native chat options/height/scroll clamp/indicators were not honored: tags=" + tags + ", scrollbar=" + scrollbar + ", outside=" + outside + ", background=" + alpha);
                image.writeTo(Path.of(System.getenv("BBS_POV_CHECK_RESULT")).getParent().resolve(iris ? "chat-history-iris.png" : "chat-history-vanilla.png"));
            }
        }
        finally
        {
            client.options.getChatWidth().setValue(width);
            client.options.getChatHeightFocused().setValue(height);
            client.options.getTextBackgroundOpacity().setValue(background);
        }
        System.out.println("PASS: actual native chat width/height/background options, scroll clamp, scrollbar and message indicators; shaders=" + iris);
    }
}
