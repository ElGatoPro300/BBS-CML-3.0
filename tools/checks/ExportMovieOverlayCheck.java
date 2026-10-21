package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.hud.HudGuiRenderer;
import mchorse.bbs_mod.client.hud.HudRenderScope;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.GpuFormat;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.stb.STBImageWrite;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Unsaved client checks use real fonts, translations, drawing and cancellation input. */
public final class ExportMovieOverlayCheck implements BBSAddonMod
{
    private boolean tested;

    private static final class Dashboard extends UIDashboard
    {
        @Override protected void registerPanels() {}
        @Override public void openWelcomeWizard() {}
    }

    private static final class FilmHost extends UIFilmPanel
    {
        FilmHost()
        {
            super(new Dashboard());
        }
        @Override
        public int getCursor()
        {
            return 12345;
        }
    }

    private static final class Recorder extends UIFilmRecorder
    {
        int width = 1080;
        int height = 1920;
        int texture;
        int stops;
        boolean preparing;

        Recorder()
        {
            super(new FilmHost());
        }
        @Override
        public int getPendingWidth()
        {
            return this.width;
        }
        @Override
        public int getPendingHeight()
        {
            return this.height;
        }
        @Override
        public int getPendingTextureId()
        {
            return this.texture;
        }
        @Override
        public int getEnd()
        {
            return 54321;
        }
        @Override
        public boolean isPreparing()
        {
            return this.preparing;
        }
        @Override
        public long getStartRecordingAtMs()
        {
            return System.currentTimeMillis() + 3000L;
        }
        @Override
        public long getRecordingStartTimeMs()
        {
            return System.currentTimeMillis() - 123450L;
        }
        @Override
        public void stop()
        {
            this.stops++;
        }
    }

    private static void verifyLayout(UIExportMovieOverlay overlay, FontRenderer font, Recorder recorder)
    {
        ExportMovieLayout layout = ExportMovieLayout.measure(overlay.area, font, recorder.width, recorder.height,
            UIKeys.FILM_EXPORTING_TITLE.get(), UIKeys.FILM_EXPORTING_SUBTITLE.get(),
            UIKeys.FILM_EXPORTING_REMAINING.format("12345.00").get(),
            UIKeys.FILM_EXPORTING_PROGRESS.format("12345.00", "54321.00", "22.7").get());
        List<Area> blocks = List.of(layout.title().area(), layout.subtitle().area(), layout.preview(),
            layout.remaining().area(), layout.progress().area(), layout.bar(), layout.cancel());
        int bottom = overlay.area.y;
        for (Area block : blocks)
        {
            require(block.y >= bottom, "Export blocks overlap");
            require(block.x >= overlay.area.x && block.ex() <= overlay.area.ex(), "Horizontal overflow");
            require(block.ey() <= overlay.area.ey(), "Vertical overflow");
            bottom = block.ey();
        }
        for (ExportMovieLayout.TextBlock block : List.of(layout.title(), layout.subtitle(), layout.remaining(), layout.progress()))
        {
            for (String line : block.lines()) require(font.getWidth(line) <= block.area().w, "Text exceeds available width");
        }
        if (layout.preview().h > 0)
        {
            require(Math.abs(layout.preview().w - layout.preview().h * (recorder.width / (float) recorder.height)) <= 2F, "Preview stretched");
        }
        if (recorder.height > recorder.width)
        {
            require(layout.bar().w > layout.preview().w, "Footer still constrained by portrait preview");
        }
    }

    private static void capture(GuiGraphicsExtractor draw, int width, int height, int movieWidth, int movieHeight, int texture, String name) throws Exception
    {
        Recorder recorder = new Recorder();
        recorder.width = movieWidth;
        recorder.height = movieHeight;
        recorder.preparing = name.contains("preparing");
        recorder.texture = recorder.preparing ? 0 : texture;
        UIBaseMenu menu = new UIBaseMenu() {};
        UIExportMovieOverlay overlay = new UIExportMovieOverlay(recorder);
        overlay.full(menu.main);
        menu.main.add(overlay);
        menu.resize(width, height);
        UIRenderingContext rendering = new UIRenderingContext(draw);
        menu.context.setup(rendering);
        menu.resize(width, height);
        verifyLayout(overlay, rendering.batcher.getFont(), recorder);
        UIButton cancel = overlay.getChildren(UIButton.class).getFirst();
        Area inputBounds = new Area(cancel.area);
        menu.mouseClicked(cancel.area.mx(), cancel.area.my(), 0);
        menu.mouseReleased(cancel.area.mx(), cancel.area.my(), 0);
        require(recorder.stops == 1, "Cancel does not work before first render");

        int scale = 2;
        TextureTarget framebuffer = new TextureTarget("export overlay check", width * scale, height * scale, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        try (HudRenderScope scope = new HudRenderScope(); HudGuiRenderer gui = new HudGuiRenderer())
        {
            Framebuffer.bindMinecraft(framebuffer);
            gui.render(framebuffer.getColorTextureView(), width, height, batcher ->
            {
                rendering.batcher = batcher;
                menu.context.setup(rendering);
                menu.context.pushViewport(menu.viewport);
                try
                {
                    overlay.render(menu.context);
                    rendering.executeRunnables();
                }
                finally
                {
                    menu.context.popViewport();
                }
            });
            Framebuffer.bindMinecraft(framebuffer);
            require(cancel.area.x == inputBounds.x && cancel.area.y == inputBounds.y, "Drawing moved the button away from its input bounds");
            menu.handleKey(InputCodes.KEY_ESCAPE, 0, InputCodes.PRESS, 0);
            require(recorder.stops == 2, "Escape does not cancel");
            ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * scale * scale * 4);
            GL11.glReadPixels(0, 0, width * scale, height * scale, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            int visible = 0;
            for (int i = 0; i < pixels.capacity(); i += 4)
            {
                if (Byte.toUnsignedInt(pixels.get(i)) > 16 || Byte.toUnsignedInt(pixels.get(i + 1)) > 16
                    || Byte.toUnsignedInt(pixels.get(i + 2)) > 16) visible++;
            }
            require(visible > 100, "Export overlay rendered a blank frame");
            Path path = Path.of("../build/export-overlay-check/" + name + ".png");
            Files.createDirectories(path.getParent());
            STBImageWrite.stbi_flip_vertically_on_write(true);
            require(STBImageWrite.stbi_write_png(path.toString(), width * scale, height * scale, 4, pixels, width * scale * 4), "Capture failed");
            STBImageWrite.stbi_flip_vertically_on_write(false);
            require(GL11.glGetError() == GL11.GL_NO_ERROR, "OpenGL error");
        }
        finally
        {
            framebuffer.destroyBuffers();
            Framebuffer.bindMinecraft(Minecraft.getInstance().gameRenderer.mainRenderTarget());
        }
    }

    private static void check(GuiGraphicsExtractor draw, String suffix) throws Exception
    {
        Pixels pixels = Pixels.fromSize(16, 16);
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++)
        {
            pixels.setColor(x, y, new Color().set(y < 8 ? 0xff28adc4 : 0xff58c72e));
        }
        pixels.rewindBuffer();
        Texture texture = Texture.textureFromPixels(pixels, GL11.GL_NEAREST);
        try
        {
            for (String language : List.of("en_us", "es_es", "de_de"))
            {
                BBSModClient.getL10n().reload(language, BBSMod.getProvider());
                BBSSettings.surfaceBlur.set(true);
                capture(draw, 260, 388, 1080, 1920, texture.id, language + "-portrait" + suffix);
                capture(draw, 480, 270, 1920, 1080, texture.id, language + "-landscape" + suffix);
                capture(draw, 220, 250, 1080, 1920, texture.id, language + "-small-preparing" + suffix);
                BBSSettings.surfaceBlur.set(false);
                capture(draw, 260, 388, 1080, 1920, texture.id, language + "-solid" + suffix);
            }
        }
        finally
        {
            texture.delete();
        }
        System.out.println("PASS: export layout, translated wrapping, aspect ratios, pre-render Cancel/Escape and shared/solid backgrounds " + suffix);
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> ScreenEvents.afterExtract(screen).register((current, draw, x, y, delta) ->
        {
            if (this.tested || client.gui.overlay() != null) return;
            this.tested = true;
            boolean blur = BBSSettings.surfaceBlur.get();
            boolean shaders = Iris.getIrisConfig().areShadersEnabled();
            String pack = Iris.getIrisConfig().getShaderPackName().orElse(null);
            try
            {
                check(draw, "-plain");
                Iris.getIrisConfig().setShaderPackName("ComplementaryReimagined_r5.9.3.zip");
                Iris.getIrisConfig().setShadersEnabled(true);
                Iris.getPipelineManager().destroyPipeline();
                Iris.loadShaderpack();
                Iris.getPipelineManager().preparePipeline(new NamespacedId("minecraft", "overworld"));
                require(Iris.getCurrentPack().isPresent() && !Iris.isFallback(), "Shader pack did not load");
                check(draw, "-shaders");
            }
            catch (Throwable error)
            {
                System.err.println("FAIL: export overlay regression");
                error.printStackTrace();
            }
            finally
            {
                BBSSettings.surfaceBlur.set(blur);
                BBSModClient.getL10n().reload(BBSSettings.language.get(), BBSMod.getProvider());
                Iris.getIrisConfig().setShaderPackName(pack);
                Iris.getIrisConfig().setShadersEnabled(shaders);
                client.stop();
            }
        }));
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
