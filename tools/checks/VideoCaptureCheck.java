import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.mixin.client.GameRendererAccessor;
import mchorse.bbs_mod.utils.VideoRecorder;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/** Run through check_java_fixture.run_fixture in a disposable build/video-capture-* game directory. */
public final class VideoCaptureCheck implements BBSAddonMod
{
    private boolean started;
    private int ticks;
    private int stage;
    private int beforeFrame;
    private Path output;

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static Path configure(String name) throws Exception
    {
        Path directory = Minecraft.getInstance().gameDirectory.toPath().resolve("verification").resolve(name);
        Files.createDirectories(directory);
        BBSSettings.videoEncoderPath.set(System.getenv("BBS_CHECK_FFMPEG"));
        BBSSettings.videoSettings.path.set(directory.toAbsolutePath().toString());
        BBSSettings.videoSettings.arguments.set("-v error -f rawvideo -pix_fmt bgr24 -s %WIDTH%x%HEIGHT% -r %FPS% -i - -an -f rawvideo -pix_fmt bgr24 -y %NAME%.bgr");
        BBSSettings.videoSettings.gameAudio.set(false);
        BBSSettings.videoSettings.motionBlur.set(0);
        BBSSettings.videoSettings.heldFrames.set(1);
        BBSSettings.videoSettings.frameRate.set(20);
        BBSSettings.videoSettings.openFolderAfterExport.set(false);
        BBSSettings.videoSettings.playSoundAfterExport.set(false);
        return directory;
    }

    private static byte[] readOutput(Path directory, int length) throws Exception
    {
        try (Stream<Path> files = Files.list(directory))
        {
            List<Path> videos = files.filter(path -> path.toString().endsWith(".bgr")).toList();
            require(videos.size() == 1, "Expected exactly one exported video in " + directory);
            byte[] bytes = Files.readAllBytes(videos.getFirst());
            require(bytes.length == length, "Missing, duplicated or incomplete exported frames: " + bytes.length + " != " + length);
            return bytes;
        }
    }

    private static void checkPixels(int width, int height, int... colors) throws Exception
    {
        VideoRecorder recorder = BBSModClient.getVideoRecorder();
        Path directory = configure("pixels-" + width + "x" + height);
        Field framebuffer = BBSRendering.class.getDeclaredField("framebuffer");
        framebuffer.setAccessible(true);
        RenderTarget previous = (RenderTarget) framebuffer.get(null);
        RenderTarget nativeTarget = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        boolean canRender = BBSRendering.canRender;
        int[] parameters = {GL11.GL_PACK_ALIGNMENT, GL11.GL_PACK_ROW_LENGTH, GL11.GL_PACK_SKIP_PIXELS, GL11.GL_PACK_SKIP_ROWS};
        int[] saved = new int[parameters.length];
        int pack = GL11.glGetInteger(GL30.GL_PIXEL_PACK_BUFFER_BINDING);
        for (int i = 0; i < parameters.length; i++)
        {
            saved[i] = GL11.glGetInteger(parameters[i]);
        }
        try (RenderPassState state = new RenderPassState())
        {
            TextureTarget source = new TextureTarget("video-capture-fixture", 8, 8, true, GpuFormat.RGBA8_UNORM);
            int sentinel = GL30.glGenBuffers();
            try
            {
                framebuffer.set(null, source);
                ((GameRendererAccessor) Minecraft.getInstance().gameRenderer).bbs$setMainRenderTarget(source);
                GL11.glDisable(GL11.GL_SCISSOR_TEST);
                GL11.glDisable(GL30.GL_FRAMEBUFFER_SRGB);
                GL11.glColorMask(true, true, true, true);
                Framebuffer.bindMinecraft(source);
                GL11.glClearColor(1F, 0F, 1F, 1F);
                GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
                BBSRendering.onRenderBeforeScreen();
                source.resize(width, height);
                recorder.startRecording(null, BBSRendering.getTexture().id, width, height);
                GL30.glBindBuffer(GL30.GL_PIXEL_PACK_BUFFER, sentinel);
                GL30.glBufferData(GL30.GL_PIXEL_PACK_BUFFER, 1024L, GL30.GL_STREAM_READ);
                int[] poisoned = {8, 19, 2, 1};
                for (int i = 0; i < parameters.length; i++)
                {
                    GL11.glPixelStorei(parameters[i], poisoned[i]);
                }
                for (int i = 0; i < colors.length; i++)
                {
                    Framebuffer.bindMinecraft(source);
                    int color = colors[i];
                    GL11.glClearColor((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, 1F);
                    GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
                    BBSRendering.canRender = true;
                    BBSRendering.onWorldGeometryComplete();
                    require(recorder.getCounter() == i, "Read pixels before the current scene copy");
                    BBSRendering.onRenderBeforeScreen();
                    require(recorder.getCounter() == i + 1, "Scene was not captured exactly once");
                    require(GL11.glGetInteger(GL30.GL_PIXEL_PACK_BUFFER_BINDING) == sentinel, "Capture changed the pack buffer binding");
                    for (int j = 0; j < parameters.length; j++)
                    {
                        require(GL11.glGetInteger(parameters[j]) == poisoned[j], "Capture changed pixel packing state");
                    }
                    require(GL11.glGetError() == GL11.GL_NO_ERROR, "Capture produced an OpenGL error");
                }
                recorder.stopRecording();
                byte[] bytes = readOutput(directory, width * height * 3 * colors.length);
                for (int i = 0; i < bytes.length; i += 3)
                {
                    int color = colors[i / (width * height * 3)];
                    require((bytes[i] & 255) == (color & 255) && (bytes[i + 1] & 255) == (color >> 8 & 255)
                        && (bytes[i + 2] & 255) == (color >> 16 & 255), "Corrupted, stale or reordered pixel at byte " + i);
                }
                System.out.println("PASS: exact first/last pixels and " + colors.length + " frame(s), " + width + "x" + height + ", resized preview and non-default pack state");
            }
            finally
            {
                recorder.stopRecording();
                framebuffer.set(null, previous);
                ((GameRendererAccessor) Minecraft.getInstance().gameRenderer).bbs$setMainRenderTarget(nativeTarget);
                source.destroyBuffers();
                GL30.glBindBuffer(GL30.GL_PIXEL_PACK_BUFFER, pack);
                GL30.glDeleteBuffers(sentinel);
                for (int i = 0; i < parameters.length; i++)
                {
                    GL11.glPixelStorei(parameters[i], saved[i]);
                }
                BBSRendering.canRender = canRender;
            }
        }
    }

    private static void checkMismatch() throws Exception
    {
        VideoRecorder recorder = BBSModClient.getVideoRecorder();
        Path directory = configure("mismatched-size");
        recorder.startRecording(null, BBSRendering.getTexture().id, 12, 6);
        recorder.recordFrame();
        require(recorder.getCounter() == 1, "Valid frame was not queued");
        BBSRendering.getTexture().bind();
        BBSRendering.getTexture().setSize(2, 2);
        BBSRendering.getTexture().unbind();
        recorder.recordFrame();
        require(!recorder.isRecording() && recorder.getCounter() == 1, "Mismatched texture was captured");
        byte[] bytes = readOutput(directory, 12 * 6 * 3);
        for (int i = 0; i < bytes.length; i += 3)
        {
            require(bytes[i] == 0 && bytes[i + 1] == 0 && (bytes[i + 2] & 255) == 255,
                "Aborted capture lost or corrupted the last valid frame");
        }
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "Mismatched capture caused an OpenGL error");
        System.out.println("PASS: mismatched texture aborts before readback and preserves the last valid frame");
    }

    private void startWorldCapture(Minecraft client, boolean hidden) throws Exception
    {
        if (client.gui.hud.isHidden() != hidden)
        {
            client.gui.hud.toggle();
        }
        this.output = configure(hidden ? "world-hidden-hud" : "world-visible-hud");
        BBSRendering.setCustomSize(true, 96, 64);
        BBSRendering.scheduleAfterNextExportFrame(() ->
            BBSModClient.getVideoRecorder().startRecording(null, BBSRendering.getTexture().id, 96, 64));
    }

    private void tick(Minecraft client) throws Exception
    {
        if (!this.started && client.gui.overlay() == null)
        {
            require(client.gameDirectory.getName().startsWith("video-capture-"), "Use a disposable video-capture-* game directory");
            require(System.getenv("BBS_CHECK_FFMPEG") != null, "Set BBS_CHECK_FFMPEG to an existing ffmpeg executable");
            this.started = true;
            client.createWorldOpenFlows().createFreshLevel("video-capture-fixture",
                new LevelSettings("video-capture-fixture", GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false),
                    true, WorldDataConfiguration.DEFAULT),
                new WorldOptions(1L, false, false), WorldPresets::createNormalWorldDimensions, client.gui.screen());
        }
        if (client.level == null || ++this.ticks < 40)
        {
            return;
        }
        VideoRecorder recorder = BBSModClient.getVideoRecorder();
        if (this.stage == 0)
        {
            checkPixels(5, 3, 0xFF0000);
            checkPixels(7, 4, 0xFF0000, 0x00FF00, 0x0000FF);
            checkPixels(12, 6, 0x00FF00, 0xFF0000);
            checkMismatch();
            this.startWorldCapture(client, false);
            this.stage = 1;
        }
        else if (recorder.getCounter() >= 3)
        {
            int count = recorder.getCounter();
            recorder.stopRecording();
            byte[] bytes = readOutput(this.output, count * 96 * 64 * 3);
            boolean nonzero = false;
            for (int i = 0; i < 96 * 64 * 3; i++)
            {
                nonzero |= bytes[i] != 0;
            }
            require(nonzero, "First world frame is empty");
            System.out.println("PASS: real world export, HUD hidden=" + client.gui.hud.isHidden() + ", " + count + " complete frames");
            if (this.stage++ == 1)
            {
                this.startWorldCapture(client, true);
            }
            else
            {
                BBSRendering.setCustomSize(false);
                client.stop();
            }
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        LevelRenderEvents.START_MAIN.register(context -> this.beforeFrame = BBSModClient.getVideoRecorder().getCounter());
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bbs_video_capture_check", "capture"), (draw, tick) ->
        {
            VideoRecorder recorder = BBSModClient.getVideoRecorder();
            if (recorder.isRecording() && recorder.getCounter() > 0)
            {
                require(recorder.getCounter() == this.beforeFrame + 1, "Missing or duplicated capture around the HUD");
            }
        });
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
