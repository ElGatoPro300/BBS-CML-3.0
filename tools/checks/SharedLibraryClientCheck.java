import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.hud.HudGuiRenderer;
import mchorse.bbs_mod.client.hud.HudRenderScope;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.l10n.L10n;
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

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.GpuFormat;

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
            ScreenEvents.afterExtract(screen).register((current, draw, x, y, delta) ->
            {
                if (!this.tested && client.gui.overlay() == null)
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

                    client.stop();
                }
            }));
    }

    private void check(Minecraft client, GuiGraphicsExtractor draw) throws Exception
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
            for (String key : new String[] {"bbs.config.developer.post_composite_depth", "bbs.config.developer.post_composite_depth-comment",
                "bbs.config.iris_improvements.enabled", "bbs.config.iris_improvements.enabled-comment", "bbs.config.iris_improvements.title",
                "bbs.config.iris_improvements.tooltip", "bbs.config.iris_improvements.soft_sort_pieces", "bbs.config.iris_improvements.soft_sort_pieces-comment",
                "bbs.ui.forms.editors.color_noshading_opacity-tooltip"})
            {
                require(!L10n.lang(key).get().equals(key), "Missing translation: " + language + ": " + key);
            }
            this.capture(client, language, "storage", "library");
            this.capture(client, language, "bbs", "iris_improvements");
        }

        BBSModClient.reloadLanguage(originalLanguage);
    }

    private void capture(Minecraft client, String language, String module, String category)
    {
        int width = client.getWindow().getGuiScaledWidth();
        int height = client.getWindow().getGuiScaledHeight();
        int pixelWidth = client.getWindow().getWidth();
        int pixelHeight = client.getWindow().getHeight();
        TextureTarget framebuffer = new TextureTarget("shared library check", pixelWidth, pixelHeight, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);

        try (HudRenderScope scope = new HudRenderScope(); HudGuiRenderer gui = new HudGuiRenderer())
        {
            gui.render(framebuffer.getColorTextureView(), width, height, batcher ->
            {
                UIBaseMenu menu = new UIBaseMenu() {};
                UIRenderingContext rendering = new UIRenderingContext(batcher.getContext());
                rendering.batcher = batcher;
                menu.context.setup(rendering);
                menu.resize(width, height);
                UISettingsOverlayPanel panel = new UISettingsOverlayPanel();
                UIOverlay.addOverlay(menu.context, panel, 0.95F, 0.95F);
                panel.selectCategory(module, category);
                menu.resize(width, height);
                menu.renderMenu(rendering, -100, -100);
                rendering.executeRunnables();
            });
            Framebuffer.bindMinecraft(framebuffer);
            File output = new File(System.getProperty("bbs.check.output"), language + "-" + category + ".png");
            output.getParentFile().mkdirs();
            new ScreenshotRecorder(output.getParentFile()).takeScreenshot(output, pixelWidth, pixelHeight);
        }
        finally
        {
            framebuffer.destroyBuffers();
            Framebuffer.bindMinecraft(client.gameRenderer.mainRenderTarget());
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
