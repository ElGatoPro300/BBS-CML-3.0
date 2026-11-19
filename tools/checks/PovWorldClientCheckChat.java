import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.hud.PovVisualActionsRenderer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.pov.PovCapture;
import mchorse.bbs_mod.film.pov.PovClientText;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatSuggestions;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.mixin.client.PovChatInputAccessor;
import mchorse.bbs_mod.mixin.client.PovChatSuggestorAccessor;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatInputSuggestor;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Captures the actual vanilla suggestion window and paints detached syntax/completion data in both pipelines. */
public final class PovWorldClientCheckChat
{
    private PovChatSuggestions captured;

    public void steps(int tick) throws Exception
    {
        if (tick == 50) this.capture();
        if (tick == 92 || tick == 172) this.render(tick == 172);
    }

    private void capture()
    {
        MinecraftClient client = MinecraftClient.getInstance();
        Screen previous = client.currentScreen;
        try
        {
            ChatScreen screen = new ChatScreen("/");
            client.setScreen(screen);
            PovChatInputAccessor input = (PovChatInputAccessor) screen;
            ChatInputSuggestor suggestor = input.bbs$getPovChatSuggestor();
            suggestor.show(false);
            PovWorldClientCheck.require(((PovChatSuggestorAccessor) suggestor).bbs$getPovWindow() != null, "Native command suggestions were not ready");
            for (int i = 0; i < 14; i++) suggestor.keyPressed(GLFW.GLFW_KEY_DOWN, 0, 0);
            Replay target = new Replay("command-capture");
            target.pov.enabled.set(true);
            PovCapture capture = new PovCapture(target);
            capture.capture(0);
            input.bbs$getPovChatInput().setText("/give @p minecraft:stone 1");
            capture.capture(1);
            capture.merge(target);
            PovChatClip recorded = target.pov.actions.getClips(PovChatClip.class).getFirst();
            this.captured = recorded.suggestions.interpolate(0F);
            PovWorldClientCheck.require(this.captured.entries().size() > 14 && this.captured.selected() == 14 && this.captured.offset() > 0
                && !this.captured.suffix().isEmpty(), "Capture lost native completion rows, keyboard selection, scroll or ghost text: " + this.captured);
            PovText syntax = recorded.formattedInput.interpolate(1F);
            PovWorldClientCheck.require(syntax.plain().equals("/give @p minecraft:stone 1") && syntax.rich().contains("color"), "Native parser syntax colors were not captured");
            PovChatClip loaded = new PovChatClip();
            loaded.fromData(recorded.toData());
            PovWorldClientCheck.require(loaded.suggestions.interpolate(0F).equals(this.captured), "Captured command window did not survive native persistence");
            target.pov.recordChat.set(false);
            Replay disabled = new Replay("disabled-chat");
            disabled.pov.enabled.set(true);
            disabled.pov.recordChat.set(false);
            PovCapture muted = new PovCapture(disabled);
            muted.capture(0);
            muted.merge(disabled);
            PovWorldClientCheck.require(disabled.pov.actions.getClips(PovChatClip.class).isEmpty(), "Disabled chat capture still recorded assistance");
        }
        finally
        {
            client.setScreen(previous);
        }
        System.out.println("PASS: actual native ChatScreen completion rows/selection/scroll/ghost, parser syntax capture, persistence and selective recording");
    }

    private void render(boolean iris) throws Exception
    {
        MinecraftClient client = MinecraftClient.getInstance();
        Film film = new Film();
        Replay replay = film.replays.addReplay();
        PovChatClip clip = new PovChatClip();
        clip.focused.insert(0F, true);
        clip.input.insert(0F, "/give @p ");
        clip.cursor.insert(0F, 9);
        clip.selection.insert(0F, 9);
        clip.formattedInput.insert(0F, PovClientText.capture(Text.literal("/give ").formatted(Formatting.RED).append(Text.literal("@p ").formatted(Formatting.AQUA))));
        List<PovChatSuggestions.Entry> rows = new ArrayList<>(this.captured.entries());
        int selected = this.captured.selected();
        rows.set(selected, new PovChatSuggestions.Entry(rows.get(selected).text(), PovClientText.capture(Text.literal("Captured command tooltip").formatted(Formatting.AQUA))));
        clip.suggestions.insert(0F, new PovChatSuggestions(rows, 1, selected, this.captured.offset(), selected, "minecraft:stone", List.of()));
        replay.pov.actions.addClip(clip);
        UIRenderingContext rendering = new UIRenderingContext(new DrawContext(client, client.getBufferBuilders().getEntityVertexConsumers()));
        PovVisualActionsRenderer.render(new MatrixStack(), rendering.batcher, new PovPlaybackFrame(film, replay, null, 20F, null), null);
        Texture texture = BBSModClient.getFramebuffers().framebuffers.get(Link.bbs("pov_chat_surface")).getMainTexture();
        int red = 0;
        int cyan = 0;
        int yellow = 0;
        try (RenderPassState state = new RenderPassState(); NativeImage image = new NativeImage(texture.width, texture.height, false))
        {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture.id);
            image.loadFromTextureImage(0, false);
            image.mirrorVertically();
            for (int y = 0; y < image.getHeight(); y++)
            {
                for (int x = 0; x < image.getWidth(); x++)
                {
                    int color = image.getColor(x, y);
                    int r = color & 255;
                    int g = color >> 8 & 255;
                    int b = color >> 16 & 255;
                    if (r > 170 && g < 130 && b < 130) red++;
                    if (r < 130 && g > 170 && b > 170) cyan++;
                    if (r > 170 && g > 170 && b < 130) yellow++;
                }
            }
            PovWorldClientCheck.require(red > 10 && cyan > 10 && yellow > 10, "Detached chat lost syntax, tooltip or selected-row colors: " + red + ", " + cyan + ", " + yellow);
            image.writeTo(Path.of(System.getenv("BBS_POV_CHECK_RESULT")).getParent().resolve(iris ? "chat-assistance-iris.png" : "chat-assistance-vanilla.png"));
        }
        PovWorldClientCheck.require(client.currentScreen == null, "Chat playback installed a live screen");
        System.out.println("PASS: actual detached command popup, tooltip and syntax GPU composition; shaders=" + iris);
        PovWorldClientCheckChatHistory.verify(iris);
    }
}
