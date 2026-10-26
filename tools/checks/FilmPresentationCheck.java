import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.api.values.ValueEditBinding;
import mchorse.bbs_mod.api.values.ValueEditHandler;
import mchorse.bbs_mod.api.values.ValueEditRequest;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmManager;
import mchorse.bbs_mod.film.FilmResolution;
import mchorse.bbs_mod.film.thumbnails.FilmThumbnailCapture;
import mchorse.bbs_mod.film.thumbnails.FilmThumbnailCodec;
import mchorse.bbs_mod.film.thumbnails.FilmThumbnailLibrary;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.UIMenuBar;
import mchorse.bbs_mod.ui.film.FilmPreviewSizing;
import mchorse.bbs_mod.ui.film.UIFilmDetailsOverlayPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.UIFilmWorkLogOverlay;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.context.UISimpleContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.tooltips.ITooltip;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.presets.UICopyPasteController;
import mchorse.bbs_mod.ui.utils.presets.UIPresetsOverlayPanel;
import mchorse.bbs_mod.utils.presets.PresetManager;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.gui.DrawContext;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CompletableFuture;

/** Isolated document, image and UI checks; user films and settings are never written. */
public final class FilmPresentationCheck implements BBSAddonMod
{
    private boolean tested;
    private FilmThumbnailLibrary library;
    private String sample;
    private long started;
    private FilmHost capturePanel;
    private Film capturedFilm;
    private CaptureOwner captureOwner;
    private Object presentation;

    private void beginAsync(String encoded) throws Exception
    {
        this.sample = encoded;
        this.library = new FilmThumbnailLibrary();
        this.library.get(encoded);
        this.started = System.currentTimeMillis();
        this.capturePanel = new FilmHost();
        this.capturedFilm = new Film();
        this.capturedFilm.resolution.set(1280, 720);
        this.captureOwner = new CaptureOwner();
        this.captureOwner.binding = this.capturedFilm.bindEdits(this.captureOwner);
        this.capturePanel.fill(this.capturedFilm);
        this.capturePanel.forceSave();
        Field field = UIFilmPanel.class.getDeclaredField("presentation");
        field.setAccessible(true);
        this.presentation = field.get(this.capturePanel);
        Method capture = this.presentation.getClass().getDeclaredMethod("capture", Texture.class);
        capture.setAccessible(true);
        Pixels pixels = Pixels.fromIntArray(2, 2, new int[] {0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFFFF});
        pixels.rewindBuffer();
        Texture source = Texture.textureFromPixels(pixels, GL11.GL_NEAREST);
        try
        {
            capture.invoke(this.presentation, source);
            capture.invoke(this.presentation, source);
        }
        finally
        {
            source.delete();
        }
    }

    private boolean finishAsync()
    {
        Texture texture = this.library.get(this.sample);
        require(System.currentTimeMillis() - this.started < 15000L, "Asynchronous image work did not complete");
        if (texture == null || this.capturedFilm.thumbnail.get().isEmpty())
        {
            return false;
        }
        require(texture.width > 0 && texture.height > 0 && this.captureOwner.saves == 2,
            "Thumbnail did not issue exactly one follow-up document save");
        this.library.clear();
        this.captureOwner.binding.close();
        System.out.println("PASS: async PNG texture upload and thumbnail follow-up save through document binding");
        return true;
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) throws Exception
    {
        FilmResolution size = new FilmResolution();
        require(size.resolveWidth(1280) == 1280 && size.resolveHeight(720) == 720, "Legacy resolution fallback changed");
        size.set(1081, 1919);
        require(size.resolveWidth(2) == 1082 && size.resolveHeight(2) == 1920, "Resolution was not normalized to even pixels");
        byte[] noise = new byte[320 * 180 * 4];
        new Random(43L).nextBytes(noise);
        String encoded = FilmThumbnailCodec.encode(noise, 320, 180);
        require(encoded.length() <= 60000, "Thumbnail exceeds document UTF storage limit");
        FilmThumbnailCodec.ImageData decoded = FilmThumbnailCodec.decode(encoded);
        require(decoded != null && decoded.width() <= 320 && decoded.height() <= 180, "PNG did not round-trip");
        require(FilmThumbnailCodec.decode("broken") == null, "Invalid thumbnail did not use the fallback");
        System.out.println("PASS: legacy defaults, even dimensions, bounded PNG and invalid image fallback");
    }

    private static String documents() throws Exception
    {
        byte[] noise = new byte[320 * 180 * 4];
        new Random(29L).nextBytes(noise);
        String encoded = FilmThumbnailCodec.encode(noise, 320, 180);
        Path folder = Files.createTempDirectory("bbs-film-presentation-");
        FilmManager manager = new FilmManager(() -> folder.toFile());
        Film film = manager.create("first");
        film.resolution.set(1080, 1920);
        film.thumbnail.set(encoded);
        require(manager.save("first", film.toData().asMap()), "Film save failed");
        Film restored = manager.load("first");
        require(restored.resolution.width.get() == 1080 && restored.resolution.height.get() == 1920
            && restored.thumbnail.get().equals(encoded), "Film presentation did not survive disk reload");
        Film copy = manager.create("copy", restored.toData().asMap());
        copy.resolution.set(1920, 1080);
        require(manager.save("copy", copy.toData().asMap()), "Film copy failed");
        require(manager.load("first").resolution.width.get() == 1080, "Duplicate shares mutable resolution");
        require(manager.rename("copy", "renamed") && manager.load("renamed").thumbnail.get().equals(encoded),
            "Rename lost thumbnail");
        require(manager.delete("renamed") && !manager.exists("renamed"), "Delete left a film behind");
        Film old = manager.create("old", new MapType());
        require(!old.resolution.isConfigured() && old.thumbnail.get().isEmpty(), "Old film format stopped loading");
        System.out.println("PASS: compressed film save/reload, copy, rename, delete and old documents");
        return encoded;
    }

    private static void sizing()
    {
        int width = BBSRendering.getVideoWidth();
        int height = BBSRendering.getVideoHeight();
        boolean custom = BBSRendering.isCustomSize();
        Integer mode = BBSSettings.editorPreviewSizeMode.getRuntimeValue();
        try
        {
            Film portrait = new Film();
            portrait.resolution.set(1080, 1920);
            Film landscape = new Film();
            landscape.resolution.set(1920, 1080);
            FilmPreviewSizing.applyExportSizeToBBS(portrait);
            require(BBSRendering.getVideoWidth() == 1080 && BBSRendering.getVideoHeight() == 1920, "Export ignored film resolution");
            FilmPreviewSizing.applyExportSizeToBBS(landscape);
            require(BBSRendering.getVideoWidth() == 1920 && BBSRendering.getVideoHeight() == 1080, "Switching films retained another resolution");
            BBSSettings.editorPreviewSizeMode.setRuntimeValue(FilmPreviewSizing.MODE_CUSTOM);
            FilmPreviewSizing.applyPreviewSizeToBBS(portrait, false, true, 800, 600);
            require(Math.abs(BBSRendering.getVideoWidth() / (float) BBSRendering.getVideoHeight() - 1080F / 1920F) < 0.01F,
                "Custom preview lost the film camera aspect");
        }
        finally
        {
            BBSRendering.setCustomSize(custom, width, height);
            BBSSettings.editorPreviewSizeMode.setRuntimeValue(mode);
        }
        System.out.println("PASS: per-film export, switching dimensions and camera preview aspect");
    }

    private static void propertiesAndPresets(DrawContext draw) throws Exception
    {
        ValueEditorLayout original = BBSSettings.editorLayoutSettings;
        try
        {
            BBSSettings.editorLayoutSettings = new ValueEditorLayout("film_presentation_check");
            UIBaseMenu menu = new UIBaseMenu() {};
            menu.context.setup(new UIRenderingContext(draw));
            menu.resize(1000, 700);
            Film film = new Film();
            film.setId("fixture");
            film.resolution.set(1080, 1920);
            FilmHost panel = new FilmHost();
            panel.fill(film);
            menu.getRoot().add(panel);
            menu.getRoot().resize();
            Class<?> type = Class.forName("mchorse.bbs_mod.ui.film.FilmLayoutController");
            Constructor<?> constructor = type.getDeclaredConstructor(UIFilmPanel.class);
            constructor.setAccessible(true);
            Object controller = constructor.newInstance(panel);
            Method snapshot = type.getDeclaredMethod("presetData");
            Method apply = type.getDeclaredMethod("applyPreset", MapType.class, int.class, int.class);
            snapshot.setAccessible(true);
            apply.setAccessible(true);
            MapType preset = (MapType) snapshot.invoke(controller);
            Field presetsField = type.getDeclaredField("presets");
            presetsField.setAccessible(true);
            presetHover(menu, (UICopyPasteController) presetsField.get(controller), preset);
            require(preset.getMap("resolution").getInt("height") == 1920, "Layout preset omitted resolution");
            film.resolution.set(1920, 1080);
            apply.invoke(controller, preset, 0, 0);
            require(film.resolution.width.get() == 1080 && film.resolution.height.get() == 1920, "Preset did not restore resolution");
            MapType legacy = new MapType();
            legacy.put("film_layout", preset.get("film_layout"));
            legacy.put("hidden_panels", new ListType());
            apply.invoke(controller, legacy, 0, 0);
            require(film.resolution.width.get() == 1080, "Legacy preset overwrote camera size");
            UIFilmDetailsOverlayPanel overlay = new UIFilmDetailsOverlayPanel(film);
            UIOverlay container = UIOverlay.addOverlay(menu.context, overlay, 380, 520);
            resolutionTyping(menu.context, overlay.width, film);
            overlay.width.callback.accept(720D);
            require(film.resolution.width.get() == 720 && film.resolution.height.get() == 1920, "Properties width control did not edit document");
            resolutionPresets(menu.context, overlay, film);
            require(!UIKeys.FILM_DETAILS_TITLE.get().isBlank(), "Properties title was not localized");
            menu.context.pushViewport(menu.viewport);
            overlay.render(menu.context);
            menu.context.popViewport();
            container.closeItself();
            workLogAndMenus(draw);
        }
        finally
        {
            BBSSettings.editorLayoutSettings = original;
        }
        System.out.println("PASS: properties edits, layout resolution presets and older layout presets");
    }

    private static void workLogAndMenus(DrawContext draw) throws Exception
    {
        Film film = new Film();
        film.setId("work_fixture");
        film.addWork("uuid-a", "First", 40L);
        film.addWork("uuid-a", "Renamed", 20L);
        film.addWork("uuid-b", "Other", 100L);
        require(film.timeSpentActive.get() == 160L && film.contributors.getList().size() == 2,
            "Work attribution split a renamed UUID or lost total time");
        require(film.contributors.getList().getFirst().name.get().equals("Renamed")
            && film.contributors.getList().getFirst().ticks.get() == 60L, "Contributor data was not updated");
        Film restored = new Film();
        restored.fromData(film.toData());
        require(restored.contributors.getList().size() == 2 && restored.timeSpentActive.get() == 160L,
            "Work attribution did not serialize");
        UIBaseMenu menu = new UIBaseMenu() {};
        menu.context.setup(new UIRenderingContext(draw));
        menu.resize(1000, 700);
        UIFilmWorkLogOverlay log = new UIFilmWorkLogOverlay(film);
        UIOverlay container = UIOverlay.addOverlay(menu.context, log, 360, 400);
        menu.context.pushViewport(menu.viewport);
        log.render(menu.context);
        menu.context.popViewport();
        container.closeItself();
        DashboardHost dashboard = new DashboardHost();
        FilmHost panel = new FilmHost();
        panel.fill(film);
        dashboard.getPanels().registerHiddenPanel(panel);
        dashboard.getPanels().panel = panel;
        UIMenuBar bar = new UIMenuBar(dashboard);
        ContextMenuManager actions = new ContextMenuManager();
        Method fileMenu = UIMenuBar.class.getDeclaredMethod("fileMenu", ContextMenuManager.class);
        fileMenu.setAccessible(true);
        fileMenu.invoke(bar, actions);
        require(actions.actions.stream().anyMatch(action -> action.label == UIKeys.FILM_PROJECT_EXPORT),
            "File menu omitted Export project");
        require(actions.actions.stream().anyMatch(action -> action.label == UIKeys.FILM_PROJECT_IMPORT),
            "File menu omitted Import project");
        actions.actions.clear();
        Method toolsMenu = UIMenuBar.class.getDeclaredMethod("toolsMenu", ContextMenuManager.class);
        toolsMenu.setAccessible(true);
        toolsMenu.invoke(bar, actions);
        require(actions.actions.stream().anyMatch(action -> action.label == UIKeys.FILM_WORK_LOG),
            "Tools menu omitted Work log");
        System.out.println("PASS: work attribution by UUID, document persistence, work log and File/Tools menu placement");
    }

    private static void resolutionTyping(UIContext context, UITrackpad field, Film film)
    {
        int original = film.resolution.width.get();
        context.focus(field);
        field.selectAll(context);
        context.setKeyTyped('0');
        field.subTextInput(context);
        require(field.textbox.getText().equals("0"), "Zero draft was rewritten");
        field.selectAll(context);
        String typed = "";
        for (char digit : "1920".toCharArray())
        {
            context.setKeyTyped(digit);
            field.subTextInput(context);
            typed += digit;
            require(field.textbox.getText().equals(typed), "Resolution draft changed while typing");
            require(film.resolution.width.get() == original, "Draft modified film before confirmation");
        }
        context.unfocus();
        require(film.resolution.width.get() == 1920, "Completed resolution was not applied");
        context.focus(field);
        field.selectAll(context);
        context.setKeyTyped('3');
        field.subTextInput(context);
        require(field.textbox.getText().equals("3"), "Odd draft was rewritten");
        context.unfocus();
        require(film.resolution.width.get() == 4, "Completed odd resolution was not normalized");
        System.out.println("PASS: resolution draft 0 to 1920 and normalization after focus loss");
    }

    private static void resolutionPresets(UIContext context, UIFilmDetailsOverlayPanel overlay, Film film)
    {
        UIIcon button = overlay.getChildren(UIIcon.class).stream()
            .filter(icon -> icon.tooltip != null && icon.tooltip.getLabel() == UIKeys.VIDEO_SETTINGS_RESOLUTION)
            .findFirst().orElseThrow();
        require(button.area.ex() < overlay.width.area.x && button.area.my() > overlay.width.area.my()
            && button.area.my() < overlay.height.area.my(), "Preset button is not centered left of both fields");
        button.callback.accept(button);
        UISimpleContextMenu menu = (UISimpleContextMenu) context.contextMenu;
        require(menu.actions.getList().size() == 7, "Resolution menu omitted existing or cinema presets");
        menu.actions.getList().get(5).runnable.run();
        require(film.resolution.width.get() == 1920 && film.resolution.height.get() == 804, "CinemaScope 1080p did not apply");
        menu.actions.getList().get(6).runnable.run();
        require(film.resolution.width.get() == 3840 && film.resolution.height.get() == 1608, "CinemaScope 4K did not apply");
        require(!UIKeys.VIDEO_SETTINGS_PRESETS_CINEMASCOPE_4K.get().startsWith("bbs."), "Cinema preset label was not localized");
        context.closeContextMenu();
        System.out.println("PASS: preset button placement and both CinemaScope selections");
    }

    private static void presetHover(UIBaseMenu menu, UICopyPasteController filmPresets, MapType preset) throws Exception
    {
        PresetManager manager = new PresetManager(Files.createTempDirectory("bbs-preset-hover-").toFile());
        manager.save("folder/sample", preset);
        MapType legacy = new MapType();
        legacy.put("film_layout", preset.get("film_layout"));
        manager.save("legacy", legacy);
        UICopyPasteController controller = new UICopyPasteController(manager, "fixture")
            .supplier(() -> preset).consumer((data, x, y) -> {}).preview(filmPresets.getPreview());
        UIPresetsOverlayPanel overlay = new UIPresetsOverlayPanel(controller, 0, 0);
        UIOverlay container = UIOverlay.addOverlay(menu.context, overlay, 300, 350);
        Method hover = UIPresetsOverlayPanel.class.getDeclaredMethod("hoverPreview", UIContext.class);
        hover.setAccessible(true);
        overlay.list.list.filter("folder/");
        menu.context.mouseX = overlay.list.list.area.x + 4;
        menu.context.mouseY = overlay.list.list.area.y + 4;
        require(hover.invoke(overlay, menu.context) == null, "Folder must not show preset properties");
        overlay.callback.accept(List.of("folder/"));
        overlay.list.list.filter("sample");
        hover.invoke(overlay, menu.context);
        Field cacheField = UIPresetsOverlayPanel.class.getDeclaredField("previewData");
        cacheField.setAccessible(true);
        Map<?, ?> cache = (Map<?, ?>) cacheField.get(overlay);
        require(cache.containsKey("folder/sample"), "Nested preset hover used the wrong path");
        ((CompletableFuture<?>) cache.get("folder/sample")).join();
        ITooltip tooltip = (ITooltip) hover.invoke(overlay, menu.context);
        require(tooltip != null && tooltip.getLabel().get().equals("sample"), "Filtered preset hover did not load");
        require(tooltip == hover.invoke(overlay, menu.context) && cache.size() == 1, "Hover did not reuse its cache");
        Field linesField = tooltip.getClass().getDeclaredField("lines");
        linesField.setAccessible(true);
        List<?> lines = (List<?>) linesField.get(tooltip);
        require(lines.size() == 3, "Preset preview must show only its name and resolution");
        menu.context.pushViewport(menu.viewport);
        overlay.render(menu.context);
        tooltip.renderTooltip(menu.context);
        menu.context.popViewport();
        menu.context.mouseY = overlay.list.list.area.ey() + 10;
        require(hover.invoke(overlay, menu.context) == null, "Hover persisted outside its list");
        overlay.callback.accept(List.of(".."));
        overlay.list.list.filter("legacy");
        menu.context.mouseY = overlay.list.list.area.y + 4;
        hover.invoke(overlay, menu.context);
        ((CompletableFuture<?>) cache.get("legacy")).join();
        tooltip = (ITooltip) hover.invoke(overlay, menu.context);
        require(tooltip != null, "Legacy preset hover failed without a saved resolution");
        require(((List<?>) linesField.get(tooltip)).size() == lines.size() - 2, "Legacy preview invented a resolution");
        container.closeItself();
        System.out.println("PASS: preset hover, nested folders, filtering, cached loading and legacy properties");
    }

    private static void capture() throws Exception
    {
        int[] colors = new int[16];
        for (int i = 0; i < colors.length; i++)
        {
            colors[i] = i < 8 ? 0xFFFF0000 : 0xFF0000FF;
        }
        Pixels sourcePixels = Pixels.fromIntArray(4, 4, colors);
        sourcePixels.rewindBuffer();
        Texture source = Texture.textureFromPixels(sourcePixels, GL11.GL_NEAREST);
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int alignment = GL11.glGetInteger(GL11.GL_PACK_ALIGNMENT);
        try
        {
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 8);
            FilmThumbnailCodec.ImageData pixels = FilmThumbnailCapture.read(source);
            require(GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) == draw
                && GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING) == read
                && GL11.glGetInteger(GL11.GL_PACK_ALIGNMENT) == 8, "Thumbnail capture leaked GL state");
            String encoded = FilmThumbnailCodec.encode(pixels.rgba(), pixels.width(), pixels.height());
            FilmThumbnailCodec.ImageData image = FilmThumbnailCodec.decode(encoded);
            require((image.rgba()[2] & 255) == 255 && (image.rgba()[0] & 255) == 0,
                "Thumbnail is upside down or has wrong channels: " + Arrays.toString(image.rgba()));
            Path artifact = Path.of("../build/film-presentation-check/thumbnail.png");
            Files.createDirectories(artifact.toAbsolutePath().getParent());
            Files.write(artifact, Base64.getDecoder().decode(encoded));
        }
        finally
        {
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, alignment);
            source.delete();
        }
        System.out.println("PASS: GPU capture, vertical orientation, channels and GL state restoration");
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
            {
                if (this.tested && this.library != null)
                {
                    try
                    {
                        if (!this.finishAsync())
                        {
                            return;
                        }
                    }
                    catch (Throwable error)
                    {
                        System.err.println("FAIL: asynchronous film presentation regression");
                        error.printStackTrace();
                    }
                    this.library = null;
                    client.scheduleStop();
                    return;
                }
                if (!this.tested && client.getOverlay() == null)
                {
                    this.tested = true;
                    boolean shaders = Iris.getIrisConfig().areShadersEnabled();
                    String pack = Iris.getIrisConfig().getShaderPackName().orElse(null);
                    try
                    {
                        main(new String[0]);
                        String encoded = documents();
                        sizing();
                        propertiesAndPresets(draw);
                        capture();
                        String language = BBSSettings.language.get();
                        try
                        {
                            BBSModClient.getL10n().reload("es_es", BBSMod.getProvider());
                            require(!UIKeys.SNOWSTORM_APPEARANCE_WIDTH.get().equals("Width"), "Language switch retained English width label");
                            propertiesAndPresets(draw);
                        }
                        finally
                        {
                            BBSModClient.getL10n().reload(language, BBSMod.getProvider());
                        }
                        if (Boolean.getBoolean("bbs.filmPresentation.shaders"))
                        {
                            Iris.getIrisConfig().setShaderPackName("ComplementaryReimagined_r5.9.3.zip");
                            Iris.getIrisConfig().setShadersEnabled(true);
                            Iris.getPipelineManager().destroyPipeline();
                            Iris.loadShaderpack();
                            Iris.getPipelineManager().preparePipeline(new NamespacedId("minecraft", "overworld"));
                            require(Iris.getCurrentPack().isPresent() && !Iris.isFallback(), "Shader pipeline did not load");
                            propertiesAndPresets(draw);
                            capture();
                            System.out.println("PASS: film thumbnail capture with shader pipeline loaded");
                        }
                        this.beginAsync(encoded);
                    }
                    catch (Throwable error)
                    {
                        System.err.println("FAIL: film presentation regression");
                        error.printStackTrace();
                    }
                    finally
                    {
                        Iris.getIrisConfig().setShaderPackName(pack);
                        Iris.getIrisConfig().setShadersEnabled(shaders);
                        if (this.library == null)
                        {
                            client.scheduleStop();
                        }
                    }
                }
            }));
    }

    private static final class DashboardHost extends UIDashboard
    {
        @Override
        protected void registerPanels()
        {}

        @Override
        public void openWelcomeWizard()
        {}
    }

    private static final class CaptureOwner implements ValueEditHandler
    {
        private ValueEditBinding binding;
        private int saves;

        @Override
        public void edit(ValueEditRequest request)
        {
            this.binding.applyConfirmed(request.target(), request.after());
        }

        @Override
        public void save()
        {
            this.saves++;
        }
    }

    private static final class FilmHost extends UIFilmPanel
    {
        private FilmHost()
        {
            super(new DashboardHost());
        }

        @Override
        public void fill(Film film)
        {
            this.data = film;
        }
    }
}
