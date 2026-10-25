import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.Settings;
import mchorse.bbs_mod.settings.SettingsThread;
import mchorse.bbs_mod.settings.ui.UISettingsOverlayPanel;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.utils.ScreenshotRecorder;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.DrawContext;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.stream.Stream;

/** Explicit development fixture: connects to the user-selected master, never edits its documents. */
public final class SharedLibraryClientCheck implements BBSAddonMod
{
    private boolean tested;

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
            {
                if (!this.tested && client.getOverlay() == null)
                {
                    this.tested = true;

                    try
                    {
                        this.check(client, draw);
                        System.out.println("PASS: shared library client, assets/settings routing and 22 live language switches");
                    }
                    catch (Throwable exception)
                    {
                        System.err.println("FAIL: shared library client");
                        exception.printStackTrace();
                    }

                    client.scheduleStop();
                }
            }));
    }

    private void check(MinecraftClient client, DrawContext draw) throws Exception
    {
        Path expected = Path.of(System.getProperty("bbs.check.master")).toRealPath();
        require(BBSMod.getLibrary().root().equals(expected), "Master root not selected");
        require(BBSMod.getAssetsFolder().toPath().toRealPath().equals(expected.resolve("assets")), "Assets not shared");
        require(BBSMod.getSettingsFolder().toPath().toRealPath().equals(expected.resolve("settings")), "Settings not shared");
        require(BBSMod.getRuntimePath("audio_cache").toPath().startsWith(BBSMod.getLibrary().local()), "Runtime escaped local root");
        require(BBSMod.getStorageConnection().settings.file.toPath().startsWith(BBSMod.getLibrary().local()), "Connection was shared");

        Settings preferences = BBSMod.getSettings().modules.get("bbs");
        byte[] sharedBefore = Files.readAllBytes(preferences.file.toPath());
        float speed = BBSSettings.editorCameraSpeed.get();
        boolean local = preferences.isLocal(BBSSettings.editorCameraSpeed);
        preferences.setLocal(BBSSettings.editorCameraSpeed, true);
        BBSSettings.editorCameraSpeed.set(speed + 0.25F);
        SettingsThread.flush();
        require(!preferences.hasSaveFailed(), "Local preference could not be saved");
        require(Arrays.equals(sharedBefore, Files.readAllBytes(preferences.file.toPath())), "Local UI preference changed master");
        BBSSettings.editorCameraSpeed.set(speed);
        SettingsThread.flush();
        if (!local)
        {
            preferences.setLocal(BBSSettings.editorCameraSpeed, false);
        }
        require(BBSSettings.editorCameraSpeed.get() == speed, "Shared preference was not restored");

        int colorCount = BBSSettings.recentColors.getCurrentColors().size();
        boolean colorsLocal = preferences.isLocal(BBSSettings.recentColors);
        if (!colorsLocal)
        {
            preferences.setLocal(BBSSettings.recentColors, true);
            preferences.setLocal(BBSSettings.recentColors, false);
            require(BBSSettings.recentColors.getCurrentColors().size() == colorCount, "Scope switch duplicated recent colors");
        }
        SettingsThread.flush();
        require(Arrays.equals(sharedBefore, Files.readAllBytes(preferences.file.toPath())), "Restoring shared preference changed master");

        try (Stream<Path> files = Files.walk(expected.resolve("assets")))
        {
            Path asset = files.filter(Files::isRegularFile).findFirst().orElseThrow();
            String relative = expected.resolve("assets").relativize(asset).toString().replace('\\', '/');
            File resolved = BBSMod.getProvider().getFile(Link.assets(relative));
            require(resolved != null && resolved.toPath().toRealPath().equals(asset.toRealPath()), "Provider did not resolve master asset");
        }

        String originalLanguage = BBSModClient.getLanguageKey();
        for (String language : new String[] {"en_us", "es_es", "ar_ar", "az_az", "de_de", "fa_ir", "fr_fr", "he_il", "hu_hu", "id_id", "ko_kr", "pl_pl", "pt_br", "pt_pt", "ru_ru", "th_th", "tr_tr", "uk_ua", "ur_pk", "vi_vn", "zh_cn", "zh_tw"})
        {
            BBSModClient.reloadLanguage(language);
            require(!UIKeys.STORAGE_HELP.get().contains("bbs.ui.storage"), "Missing localized help: " + language);
            require(!UIKeys.STORAGE_LOCAL.get().contains("bbs.ui.storage"), "Missing localized scope: " + language);
            require(!UIKeys.STORAGE_SAVE_FAILED.get().contains("bbs.ui.storage"), "Missing localized error: " + language);
            this.capture(client, draw, language);
        }

        BBSModClient.reloadLanguage(originalLanguage);
    }

    private void capture(MinecraftClient client, DrawContext draw, String language)
    {
        UIBaseMenu menu = new UIBaseMenu() {};
        UIRenderingContext rendering = new UIRenderingContext(draw);
        menu.context.setup(rendering);
        double originalScale = client.getWindow().getScaleFactor();
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorter sorting = RenderSystem.getVertexSorting();
        client.getWindow().setScaleFactor(1D);
        int width = client.getWindow().getFramebufferWidth();
        int height = client.getWindow().getFramebufferHeight();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0F, width, height, 0F, 1000F, 21000F), VertexSorter.BY_Z);
        menu.resize(width, height);
        UISettingsOverlayPanel panel = new UISettingsOverlayPanel();
        UIOverlay.addOverlay(menu.context, panel, 0.95F, 0.95F);
        panel.selectCategory("storage", "library");
        menu.resize(width, height);
        SimpleFramebuffer framebuffer = new SimpleFramebuffer(width, height, true, false);

        try
        {
            framebuffer.beginWrite(true);
            framebuffer.setClearColor(0F, 0F, 0F, 1F);
            framebuffer.clear(false);
            draw.getMatrices().push();

            try
            {
                menu.renderMenu(rendering, -100, -100);
                rendering.executeRunnables();
                draw.draw();
            }
            finally
            {
                draw.getMatrices().pop();
            }

            File output = new File(System.getProperty("bbs.check.output"), language + ".png");
            output.getParentFile().mkdirs();
            new ScreenshotRecorder(output.getParentFile()).takeScreenshot(output, width, height);
        }
        finally
        {
            client.getWindow().setScaleFactor(originalScale);
            RenderSystem.setProjectionMatrix(projection, sorting);
            framebuffer.delete();
            client.getFramebuffer().beginWrite(true);
        }
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
