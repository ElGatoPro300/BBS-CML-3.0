package checks.textures;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.ui.ValueColors;
import mchorse.bbs_mod.textures.TextureProject;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.textures.TextureEditSession;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureEditor;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.color.UIColorPicker;
import mchorse.bbs_mod.ui.textures.TextureLayerThumbnails;
import mchorse.bbs_mod.ui.textures.UITextureBrowser;
import mchorse.bbs_mod.ui.textures.UITextureLayersPanel;
import mchorse.bbs_mod.utils.IOUtils;
import mchorse.bbs_mod.utils.ScreenshotRecorder;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.DrawContext;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

import org.lwjgl.opengl.GL11;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;

/** Development-only UI regression fixture, loaded explicitly through fabric.addMods. */
public class TextureWorkspaceCheck implements BBSAddonMod
{
    private boolean captured;
    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientLifecycleEvents.CLIENT_STARTED.register((client) -> client.execute(this::run));
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterRender(screen).register((current, draw, mouseX, mouseY, delta) ->
            {
                if (!this.captured && client.getOverlay() == null)
                {
                    this.captured = true;
                    try
                    {
                        this.capture(client, draw, width, height);
                    }
                    catch (Throwable error)
                    {
                        System.err.println("FAIL: texture workspace render capture");
                        error.printStackTrace();
                    }
                }
            }));
    }

    private void run()
    {
        ValueColors favorites = BBSSettings.favoriteColors;
        ValueColors recent = BBSSettings.recentColors;
        ValueBoolean hsv = BBSSettings.hsvColorPicker;
        try
        {
            checkWorkspace();
            this.checkLanguages();
            System.out.println("PASS: texture workspace popup/embedded colors, layout and thumbnail lifecycle");
        }
        catch (Throwable error)
        {
            System.err.println("FAIL: texture workspace check");
            error.printStackTrace();
        }
        finally
        {
            BBSSettings.favoriteColors = favorites;
            BBSSettings.recentColors = recent;
            BBSSettings.hsvColorPicker = hsv;
        }
    }

    private void checkLanguages() throws IOException
    {
        String[] locales = {"ar_ar", "az_az", "de_de", "en_us", "es_es", "fa_ir", "fr_fr", "he_il", "hu_hu", "id_id", "ko_kr",
            "pl_pl", "pt_br", "pt_pt", "ru_ru", "th_th", "tr_tr", "uk_ua", "ur_pk", "vi_vn", "zh_cn", "zh_tw"};
        L10n localization = BBSModClient.getL10n();
        try
        {
            for (String locale : locales)
            {
                localization.reload(locale, BBSMod.getProvider());
                try (InputStream stream = BBSMod.getProvider().getAsset(Link.assets("strings/" + locale + ".json")))
                {
                    MapType source = DataToString.mapFromString(IOUtils.readText(stream));
                    require(UIKeys.TEX_COLOR_TITLE.get().equals(source.getString("bbs.ui.textures.editor.color_title")), "Color title did not switch language");
                    require(UIKeys.TEX_PALETTE_TITLE.get().equals(source.getString("bbs.ui.textures.editor.palette_title")), "Palette title did not switch language");
                    require(UIKeys.TEX_CANVAS_BACKGROUND.get().equals(source.getString("bbs.ui.textures.editor.canvas_background")), "Background title did not switch language");
                    require(UIKeys.TEX_FIT_VIEW.get().equals(source.getString("bbs.ui.textures.editor.fit_view")), "Fit action did not switch language");
                }
            }
            System.out.println("PASS: texture UI language switching in all 22 locales");
        }
        finally
        {
            localization.reload();
        }
    }

    public static void checkWorkspace()
    {
        BBSSettings.favoriteColors = new ValueColors("favorites");
        BBSSettings.recentColors = new ValueColors("recent");
        BBSSettings.hsvColorPicker = new ValueBoolean("hsv", true);
        UIColorPicker embedded =
            new UIColorPicker((color) -> {}).editAlpha().embedded();
        UIElement host = new UIElement();
        host.add(embedded);
        for (int[] size : new int[][] {{220, 260}, {340, 400}, {180, 160}})
        {
            embedded.xy(10, 20).wh(size[0], size[1]);
            embedded.resize();
            require(embedded.area.w == size[0] && embedded.area.h == size[1], "Embedded picker changed parent dimensions");
            require(embedded.alpha.ex() <= embedded.area.ex() && embedded.picker.ey() <= embedded.area.ey(), "Embedded fields escaped parent");
            require(embedded.picker.w > 100 && embedded.picker.h > 100, "Embedded color field collapsed");
        }
        UIContext context = new UIContext(null);
        context.mouseX = -100;
        context.mouseY = -100;
        embedded.subMouseClicked(context);
        require(embedded.hasParent(), "Click outside dismissed embedded picker");
        UIColorPicker popup =
            new UIColorPicker((color) -> {}).editAlpha();
        host.add(popup);
        popup.xy(10, 20);
        popup.resize();
        require(popup.area.w > 132 && popup.picker.w == 132, "Popup sizing changed");
        popup.subMouseClicked(context);
        require(!popup.hasParent(), "Popup no longer dismisses outside");
        class Editor extends UITextureEditor
        {
            void initialize(TextureProject project)
            {
                this.setSession(new TextureEditSession(project));
            }
        }
        Editor editor = new Editor();
        TextureProject project = new TextureProject();
        project.initialize(2, 2, new int[] {0xffff0000, 0xffff0000, 0xffff0000, 0xffff0000}, "red");
        project.addLayer("blue", new int[] {0xff0000ff, 0xff0000ff, 0xff0000ff, 0xff0000ff});
        editor.initialize(project);
        editor.setTextureLink(Link.assets("textures/test.png"));
        UITextureBrowser browser = new UITextureBrowser(null);
        browser.getCurrentTab().setEditor(editor);
        browser.refreshView();
        for (int[] size : new int[][] {{960, 500}, {640, 360}, {1280, 720}})
        {
            browser.wh(size[0], size[1]);
            browser.resize();
            require(editor.area.w > size[0] / 2, "Canvas lost its majority of workspace width");
            require(editor.area.y >= browser.area.y + 45, "Canvas overlaps toolbars");
            require(editor.area.ey() < browser.area.ey(), "Canvas overlaps status bar");
        }
        TextureLayerThumbnails thumbnails = new TextureLayerThumbnails();
        try
        {
            thumbnails.update(editor);
            long generation = editor.session().surface.generation();
            thumbnails.update(editor);
            require(editor.session().surface.generation() == generation, "Thumbnail refreshed an unchanged document surface");
            project.resize(4, 4, true, 0, 0);
            editor.session().invalidate();
            thumbnails.update(editor);
            project.layers.getAllTyped().removeLast();
            editor.session().invalidate();
            thumbnails.update(editor);
            require(GL11.glGetError() == GL11.GL_NO_ERROR, "GL error updating or shrinking layer atlas");
        }
        finally
        {
            thumbnails.close();
            editor.closeDocument();
        }
    }

    private void capture(MinecraftClient client, DrawContext draw, int width, int height)
    {
        class Editor extends UITextureEditor
        {
            void initialize(TextureProject project)
            {
                this.setSession(new TextureEditSession(project));
            }
        }
        int[] pixels = new int[256];
        for (int y = 2; y < 14; y++)
        {
            for (int x = 2; x < 14; x++)
            {
                if ((x - 8) * (x - 8) + (y - 8) * (y - 8) < 35)
                {
                    pixels[x + y * 16] = 0xff00e78c;
                }
            }
        }
        TextureProject project = new TextureProject();
        project.initialize(16, 16, pixels, UIKeys.TEX_LAYER_DEFAULT.format(1).get());
        int[] top = new int[256];
        for (int y = 3; y < 13; y++)
        {
            for (int x = 4; x < 12; x++)
            {
                if (pixels[x + y * 16] != 0)
                {
                    top[x + y * 16] = 0xffe0009d;
                }
            }
        }
        project.addLayer(UIKeys.TEX_LAYER_DEFAULT.format(2).get(), top);
        Editor editor = new Editor();
        editor.initialize(project);
        editor.setTextureLink(Link.assets("textures/preview.png"));
        UITextureBrowser browser = new UITextureBrowser(null);
        UIBaseMenu menu = new UIBaseMenu() {};
        menu.main.add(browser);
        browser.full(menu.main);
        browser.getCurrentTab().setEditor(editor);
        browser.tools.bind(editor);
        editor.colorSupplier(() -> browser.tools.primary.picker.color);
        editor.backgroundSupplier(() -> (float) browser.tools.brightness.getValue());
        browser.tools.primary.setColor(0xffff008c);
        browser.refreshView();
        UIRenderingContext rendering = new UIRenderingContext(draw);
        menu.context.setup(rendering);
        double originalScale = client.getWindow().getScaleFactor();
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorter sorting = RenderSystem.getVertexSorting();
        client.getWindow().setScaleFactor(1D);
        width = client.getWindow().getFramebufferWidth();
        height = client.getWindow().getFramebufferHeight();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0F, width, height, 0F, 1000F, 21000F),
            VertexSorter.BY_Z);
        menu.resize(width, height);
        SimpleFramebuffer framebuffer = new SimpleFramebuffer(
            client.getWindow().getFramebufferWidth(), client.getWindow().getFramebufferHeight(), true, false);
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
            File output = new File("../build/texture-workspace-check/workspace.png");
            output.getParentFile().mkdirs();
            new ScreenshotRecorder(output.getParentFile()).takeScreenshot(output,
                client.getWindow().getFramebufferWidth(), client.getWindow().getFramebufferHeight());
            System.out.println("PASS: texture workspace rendered to " + output.getAbsolutePath());
        }
        finally
        {
            client.getWindow().setScaleFactor(originalScale);
            RenderSystem.setProjectionMatrix(projection, sorting);
            framebuffer.delete();
            client.getFramebuffer().beginWrite(true);
            editor.closeDocument();
            for (UITextureLayersPanel panel : browser.getChildren(UITextureLayersPanel.class))
            {
                panel.release();
            }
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
