import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.utils.ScreenshotRecorder;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

/** Exercises real PNG output in a disposable screenshot-capture-* client directory. */
public final class ScreenshotCaptureCheck implements BBSAddonMod
{
    private boolean started;
    private int ticks;

    private static void require(boolean value, String message)
    {
        if (!value)
        {
            throw new AssertionError(message);
        }
    }

    private static int color(int x, int y)
    {
        return 0xFF000000 | ((x * 47 + y * 13) % 256) << 16 | ((y * 61 + x * 7) % 256) << 8 | (x * 31 + y * 29) % 256;
    }

    private static void check(int width, int height, boolean screen) throws Exception
    {
        Path output = MinecraftClient.getInstance().runDirectory.toPath().resolve("verification");
        Files.createDirectories(output);
        ScreenshotRecorder recorder = new ScreenshotRecorder(output.toFile());
        Path file = output.resolve(width + "x" + height + "-" + screen + ".png");
        Files.deleteIfExists(file);
        int[] parameters = {GL11.GL_PACK_ALIGNMENT, GL11.GL_PACK_ROW_LENGTH, GL11.GL_PACK_SKIP_PIXELS, GL11.GL_PACK_SKIP_ROWS, GL11.GL_PACK_SWAP_BYTES};
        int[] saved = new int[parameters.length];
        int[] poisoned = {8, width + 9, 2, 1, 1};
        for (int i = 0; i < parameters.length; i++)
        {
            saved[i] = GL11.glGetInteger(parameters[i]);
        }
        int previousPack = GL11.glGetInteger(GL30.GL_PIXEL_PACK_BUFFER_BINDING);
        int pack = GL30.glGenBuffers();
        try (RenderPassState state = new RenderPassState())
        {
            SimpleFramebuffer source = new SimpleFramebuffer(width, height, true, MinecraftClient.IS_SYSTEM_MAC);
            try
            {
                source.beginWrite(true);
                GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, source.fbo);
                GL11.glDisable(GL30.GL_FRAMEBUFFER_SRGB);
                GL11.glEnable(GL11.GL_SCISSOR_TEST);
                GL11.glColorMask(true, true, true, true);
                for (int y = 0; y < height; y++)
                {
                    for (int x = 0; x < width; x++)
                    {
                        int c = color(x, y);
                        GL11.glScissor(x, y, 1, 1);
                        GL11.glClearColor((c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F, 1F);
                        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
                    }
                }
                GL30.glBindBuffer(GL30.GL_PIXEL_PACK_BUFFER, pack);
                GL30.glBufferData(GL30.GL_PIXEL_PACK_BUFFER, 4096L, GL30.GL_STREAM_READ);
                for (int i = 0; i < parameters.length; i++)
                {
                    GL11.glPixelStorei(parameters[i], poisoned[i]);
                }
                int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
                if (screen)
                {
                    recorder.takeScreenshot(file.toFile(), width, height);
                }
                else
                {
                    recorder.takeScreenshot(file.toFile(), source.getColorAttachment(), width, height);
                    try
                    {
                        recorder.takeScreenshot(output.resolve("invalid.png").toFile(), source.getColorAttachment(), width + 1, height);
                        throw new AssertionError("Mismatched dimensions accepted");
                    }
                    catch (IllegalArgumentException expected)
                    {}
                }
                require(GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D) == texture, "Texture binding changed");
                require(GL11.glGetInteger(GL30.GL_PIXEL_PACK_BUFFER_BINDING) == pack, "Pack buffer changed");
                for (int i = 0; i < parameters.length; i++)
                {
                    require(GL11.glGetInteger(parameters[i]) == poisoned[i], "Pixel state changed");
                }
                require(GL11.glGetError() == GL11.GL_NO_ERROR, "OpenGL error");
                BufferedImage image = null;
                for (int attempt = 0; attempt < 100 && image == null; attempt++)
                {
                    Thread.sleep(20L);
                    try
                    {
                        image = ImageIO.read(file.toFile());
                    }
                    catch (IOException pending)
                    {}
                }
                require(image != null && image.getWidth() == width && image.getHeight() == height, "PNG missing or wrong size");
                for (int y = 0; y < height; y++)
                {
                    for (int x = 0; x < width; x++)
                    {
                        require(image.getRGB(x, height - 1 - y) == color(x, y), "Corrupted PNG pixel " + x + "," + y);
                    }
                }
                require(!Files.exists(output.resolve("invalid.png")), "Invalid capture wrote a PNG");
                System.out.println("PASS: exact PNG pixels, orientation, dimensions and restored GL state " + width + "x" + height + " screen=" + screen);
            }
            finally
            {
                source.delete();
            }
        }
        finally
        {
            GL30.glBindBuffer(GL30.GL_PIXEL_PACK_BUFFER, previousPack);
            GL30.glDeleteBuffers(pack);
            for (int i = 0; i < parameters.length; i++)
            {
                GL11.glPixelStorei(parameters[i], saved[i]);
            }
        }
    }

    private void tick(MinecraftClient client) throws Exception
    {
        if (!this.started && client.getOverlay() == null)
        {
            require(client.runDirectory.getName().startsWith("screenshot-capture-"), "Use a disposable client directory");
            this.started = true;
            client.createIntegratedServerLoader().createAndStart("screenshot-fixture",
                new LevelInfo("screenshot-fixture", GameMode.CREATIVE, false, Difficulty.PEACEFUL,
                    true, new GameRules(), DataConfiguration.SAFE_MODE),
                new GeneratorOptions(1L, false, false), WorldPresets::createDemoOptions, client.currentScreen);
        }
        if (client.world == null || ++this.ticks < 60)
        {
            return;
        }
        check(13, 7, false);
        check(7, 13, false);
        check(13, 7, true);
        check(7, 13, true);
        client.scheduleStop();
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            try
            {
                this.tick(client);
            }
            catch (Throwable error)
            {
                error.printStackTrace();
                System.exit(1);
            }
        });
    }
}
