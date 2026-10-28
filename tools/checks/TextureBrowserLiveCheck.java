import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSResources;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureEditor;
import mchorse.bbs_mod.ui.forms.editors.panels.UIModelFormPanel;
import mchorse.bbs_mod.ui.forms.editors.utils.UIFormRenderer;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.textures.UITextureBrowser;
import mchorse.bbs_mod.ui.textures.UITextureModelPreview;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.DrawContext;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.UUID;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

/** Native asset notifications and real document/preview tab transitions. */
public final class TextureBrowserLiveCheck implements BBSAddonMod
{
    private final String name = "__texture_browser_check_" + UUID.randomUUID();
    private Path directory;
    private UIBaseMenu menu;
    private UITexturePicker picker;
    private UITextureBrowser browser;
    private SimpleFramebuffer target;
    private Texture previous;
    private long deadline;
    private long revision;
    private int stage;
    private boolean done;

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private Link link(String file)
    {
        return Link.assets(this.name + "/" + file);
    }

    private void write(String file, int color) throws Exception
    {
        BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 64; x++)
        {
            for (int y = 0; y < 64; y++) image.setRGB(x, y, color);
        }
        ImageIO.write(image, "png", this.directory.resolve(file).toFile());
    }

    private boolean contains(String file)
    {
        return this.browser.getEntries().stream().anyMatch(entry -> entry.link().equals(this.link(file)));
    }

    private void initialize(DrawContext draw) throws Exception
    {
        this.deadline = System.nanoTime() + 60_000_000_000L;
        this.revision = BBSResources.getAssetRevision();
        this.directory = BBSMod.getAssetsFolder().toPath().resolve(this.name);
        Files.createDirectory(this.directory);
        for (int i = 0; i < 80; i++) this.write(String.format("%02d.png", i), 0xFF00FFFF);
        this.menu = new UIBaseMenu() {};
        this.menu.context.setup(new UIRenderingContext(draw));
        this.menu.resize(1000, 600);
        ModelForm source = new ModelForm();
        source.model.set("player/alex");
        source.texture.set(this.link("00.png"));
        UIModelFormPanel panel = new UIModelFormPanel(null);
        this.menu.getRoot().add(panel);
        panel.startEdit(source);
        panel.pick.callback.accept(panel.pick);
        this.picker = this.menu.overlay.getChildren(UITexturePicker.class).get(0);
        require(this.picker.getPreviewModel().equals(source.model.get()), "Model form panel lost the origin model");
        panel.removeFromParent();
        this.browser = this.picker.browser;
        this.browser.refreshResources();
        this.target = new SimpleFramebuffer(MinecraftClient.getInstance().getWindow().getFramebufferWidth(),
            MinecraftClient.getInstance().getWindow().getFramebufferHeight(), true);
    }

    private void render(DrawContext draw)
    {
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        ProjectionType sorter = RenderSystem.getProjectionType();
        double scale = MinecraftClient.getInstance().getWindow().getScaleFactor();
        try
        {
            draw.draw();
            MinecraftClient.getInstance().getWindow().setScaleFactor(1D);
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0F, this.target.textureWidth, this.target.textureHeight, 0F, 1000F, 21000F), ProjectionType.ORTHOGRAPHIC);
            this.target.clear();
            this.target.beginWrite(true);
            UIRenderingContext rendering = new UIRenderingContext(draw);
            this.menu.context.setup(rendering);
            this.menu.renderMenu(rendering, -100, -100);
            rendering.executeRunnables();
            draw.draw();
        }
        finally
        {
            RenderSystem.setProjectionMatrix(projection, sorter);
            MinecraftClient.getInstance().getWindow().setScaleFactor(scale);
            MinecraftClient.getInstance().getFramebuffer().beginWrite(true);
        }
    }

    private void previewCheck(DrawContext draw) throws Exception
    {
        this.browser.openInEditor(this.link("00.png"));
        UITextureEditor first = this.browser.getCurrentEditor();
        require(first.getPreviewModel().model.get().equals("player/alex"), "Origin model was not propagated");
        first.getPreviewModel().model.set("player/steve");
        this.browser.openInEditor(this.link("01.png"));
        UITextureEditor second = this.browser.getCurrentEditor();
        require(first != second && second.getPreviewModel() != first.getPreviewModel(), "Tabs share a preview model");
        require(second.getPreviewModel().model.get().equals("player/alex"), "New tab inherited another tab's manual selection");
        UITextureModelPreview preview = new UITextureModelPreview(this.browser::getCurrentEditor);
        preview.set(0, 0, 400, 400);
        this.menu.getRoot().add(preview);
        preview.resize();
        try
        {
            this.render(draw);
            UIFormRenderer renderer = preview.getChildren(UIFormRenderer.class).get(0);
            require(renderer.form == second.getPreviewModel(), "Second document was not rendered");
            this.browser.switchTab(0);
            this.render(draw);
            require(renderer.form == first.getPreviewModel() && first.getPreviewModel().model.get().equals("player/steve"), "Manual model choice was lost on tab switch");
            require(this.picker.getPreviewModel().equals("player/alex"), "Preview edits leaked to origin");
            require(!first.isDirty() && !second.isDirty(), "Preview choice dirtied image documents");
            System.out.println("PASS: origin model, independent manual choices, actual preview rendering and clean tab switching");
        }
        finally
        {
            preview.release();
            preview.removeFromParent();
        }
    }

    private void advance(DrawContext draw) throws Exception
    {
        require(System.nanoTime() < this.deadline, "Timed out awaiting native file notification at stage " + this.stage);
        this.render(draw);
        if (this.stage == 0 && BBSResources.getAssetRevision() > this.revision)
        {
            require(this.browser.getEntries().size() == 80, "Initial directory listing");
            this.browser.grid.select(this.browser.getEntries().get(0), false);
            this.browser.grid.select(this.browser.getEntries().get(1), true);
            this.browser.grid.scroll.setScroll(120D);
            this.revision = BBSResources.getAssetRevision();
            this.write("new.png", 0xFFFF0000);
            this.stage = 1;
        }
        else if (this.stage == 1 && this.contains("new.png"))
        {
            require(this.browser.getEntries().size() == 81, "Create notification did not refresh the listing");
            require(this.browser.grid.getSelected().size() == 2 && this.browser.grid.scroll.getScroll() == 120D, "Live refresh lost multi-selection or scroll");
            this.previous = BBSModClient.getTextures().getTexture(this.link("00.png"));
            this.revision = BBSResources.getAssetRevision();
            this.write("00.png", 0xFFFF0000);
            this.stage = 2;
        }
        else if (this.stage == 2 && BBSResources.getAssetRevision() > this.revision
            && BBSModClient.getTextures().getTexture(this.link("00.png")) != this.previous)
        {
            Files.delete(this.directory.resolve("01.png"));
            Files.move(this.directory.resolve("new.png"), this.directory.resolve("renamed.png"));
            this.stage = 3;
        }
        else if (this.stage == 3 && !this.contains("01.png") && !this.contains("new.png") && this.contains("renamed.png"))
        {
            require(this.browser.grid.getSelected().size() == 1 && this.browser.grid.getSelected().get(0).link().equals(this.link("00.png")), "Deleted file left a stale selection");
            require(this.browser.grid.scroll.getScroll() == 120D, "Delete/rename reset scroll");
            System.out.println("PASS: real native create/replace/delete/rename notifications with preserved folder, multi-selection and scroll");
            this.write("01.png", 0xFF00FFFF);
            this.previewCheck(draw);
            boolean shaders = Iris.getIrisConfig().areShadersEnabled();
            String pack = Iris.getIrisConfig().getShaderPackName().orElse(null);
            try
            {
                Iris.getIrisConfig().setShaderPackName("ComplementaryReimagined_r5.9.3.zip");
                Iris.getIrisConfig().setShadersEnabled(true);
                Iris.getPipelineManager().destroyPipeline();
                Iris.loadShaderpack();
                Iris.getPipelineManager().preparePipeline(new NamespacedId("minecraft", "overworld"));
                require(Iris.getCurrentPack().isPresent() && !Iris.isFallback(), "Shader pipeline unavailable");
                UITextureModelPreview preview = new UITextureModelPreview(this.browser::getCurrentEditor);
                preview.set(0, 0, 400, 400);
                this.menu.getRoot().add(preview);
                preview.resize();
                try
                {
                    this.browser.switchTab(1);
                    this.render(draw);
                    require(BBSModClient.getModels().getModel("player/alex") != null, "Alex was not loaded for the preview");
                    this.browser.switchTab(0);
                    this.render(draw);
                    require(BBSModClient.getModels().getModel("player/steve") != null, "Steve was not loaded for the preview");
                }
                finally
                {
                    preview.release();
                    preview.removeFromParent();
                }
                System.out.println("PASS: texture model preview rendering and tab switching with Complementary");
            }
            finally
            {
                Iris.getIrisConfig().setShaderPackName(pack);
                Iris.getIrisConfig().setShadersEnabled(shaders);
            }
            this.finish();
        }
    }

    private void finish() throws Exception
    {
        this.done = true;
        if (this.browser != null)
        {
            this.browser.closeDocuments(() -> {});
        }
        if (this.target != null) this.target.delete();
        if (this.directory != null)
        {
            try (Stream<Path> paths = Files.walk(this.directory))
            {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
        MinecraftClient.getInstance().scheduleStop();
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
        {
            if (this.done || client.getOverlay() != null) return;
            try
            {
                if (this.directory == null) this.initialize(draw);
                this.advance(draw);
            }
            catch (Throwable error)
            {
                System.err.println("FAIL: live texture browser regression");
                error.printStackTrace();
                try { this.finish(); } catch (Exception cleanup) { cleanup.printStackTrace(); client.scheduleStop(); }
            }
        }));
    }
}
