package mchorse.bbs_mod.ui.framework;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.discord.DiscordPresenceManager;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.importers.IImportPathProvider;
import mchorse.bbs_mod.importers.ImporterContext;
import mchorse.bbs_mod.importers.Importers;
import mchorse.bbs_mod.importers.types.IImporter;
import mchorse.bbs_mod.mixin.client.GameRendererAccessor;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.IFileDropListener;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.FFMpegUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.text.Text;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class UIScreen extends Screen implements IFileDropListener
{
    private UIBaseMenu menu;
    private UIRenderingContext context;

    private final UIScreenScale scale = new UIScreenScale();

    public static void open(UIBaseMenu menu)
    {
        MinecraftClient.getInstance().setScreen(new UIScreen(Text.empty(), menu));
    }

    public static UIBaseMenu getCurrentMenu()
    {
        Screen currentScreen = MinecraftClient.getInstance().currentScreen;

        if (currentScreen instanceof UIScreen uiScreen)
        {
            return uiScreen.menu;
        }

        return null;
    }

    public UIScreen(Text title, UIBaseMenu menu)
    {
        super(title);

        MinecraftClient mc = MinecraftClient.getInstance();

        this.menu = menu;
        this.context = new UIRenderingContext(new DrawContext(mc, new GuiRenderState(), mc.getWindow().getScaledWidth(), mc.getWindow().getScaledHeight()));

        this.menu.context.setup(this.context);
    }

    public UIBaseMenu getMenu()
    {
        return this.menu;
    }

    public double getScaleOverride()
    {
        return this.scale.getOverride();
    }

    public void update()
    {
        this.scale.refresh(this.client);

        this.menu.update();
    }

    public void renderInWorld(WorldRenderContext context)
    {
        this.menu.renderInWorld(context);
    }

    @Override
    public void onFilesDropped(List<Path> paths)
    {
        super.onFilesDropped(paths);

        String[] filePaths = new String[paths.size()];
        int i = 0;

        for (Path path : paths)
        {
            filePaths[i] = path.toAbsolutePath().toString();

            i += 1;
        }

        this.acceptFilePaths(filePaths);
    }

    @Override
    public void removed()
    {
        this.scale.close(this.client);

        super.removed();

        this.menu.onClose(null);
        DiscordPresenceManager.INSTANCE.onBbsUiClosed();

        if (this.menu.canHideHUD())
        {
            MinecraftClient.getInstance().options.hudHidden = false;
        }
    }

    @Override
    public void onDisplayed()
    {
        this.scale.open(this.client);

        super.onDisplayed();

        this.menu.onOpen(null);
        DiscordPresenceManager.INSTANCE.onBbsUiOpened(this.menu);

        if (this.menu.canHideHUD())
        {
            MinecraftClient.getInstance().options.hudHidden = true;
        }
    }

    @Override
    public boolean shouldPause()
    {
        return this.menu.canPause();
    }

    @Override
    protected void init()
    {
        super.init();

        this.menu.resize(this.width, this.height);
    }

    @Override
    public void resize(int width, int height)
    {
        this.scale.refresh(this.client);
        super.resize(width, height);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled)
    {
        return this.menu.mouseClicked((int) click.x(), (int) click.y(), click.button());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount)
    {
        return this.menu.mouseScrolled((int) mouseX, (int) mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean mouseReleased(Click click)
    {
        return this.menu.mouseReleased((int) click.x(), (int) click.y(), click.button());
    }

    @Override
    public boolean keyPressed(KeyInput input)
    {
        return this.menu.handleKey(input.key(), input.scancode(), BBSRendering.lastAction, input.modifiers());
    }

    @Override
    public boolean keyReleased(KeyInput input)
    {
        return this.menu.handleKey(input.key(), input.scancode(), GLFW.GLFW_RELEASE, input.modifiers());
    }

    @Override
    public boolean charTyped(CharInput input)
    {
        this.menu.handleTextInput((char) input.codepoint());

        return true;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta)
    {}

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta)
    {
        if (BBSModClient.getWindows().inputHandle() != 0L)
        {
            mouseX = -10000;
            mouseY = -10000;
        }

        super.render(context, mouseX, mouseY, delta);

        BBSModClient.getTextures().getModelPreviews().beginFrame();

        this.context.batcher.setContext(context);
        this.menu.context.setTransition(this.client.getRenderTickCounter().getTickProgress(false));
        try (RenderPassState state = new RenderPassState())
        {
            MatrixStackUtils.cacheMatrices();
            try
            {
                Framebuffer.bindMinecraft(this.client.getFramebuffer());
                BBSRendering.setProjectionMatrix(new Matrix4f().setOrtho(0F, this.menu.width, this.menu.height, 0F, -1000F, 1000F), ProjectionType.ORTHOGRAPHIC);
                RenderSystem.setShaderFog(((GameRendererAccessor) this.client.gameRenderer).bbs$getFogRenderer().getFogBuffer(FogRenderer.FogType.NONE));
                this.menu.renderMenu(this.context, mouseX, mouseY);
                this.menu.context.render.executeRunnables();
            }
            finally
            {
                MatrixStackUtils.restoreMatrices();
            }
        }
    }

    @Override
    public void acceptFilePaths(String[] paths)
    {
        if (this.menu == null)
        {
            return;
        }

        IImportPathProvider activeProvider = null;
        File directory = null;
        boolean open = true;

        for (IImportPathProvider provider : this.menu.getRoot().getChildren(IImportPathProvider.class))
        {
            directory = provider.getImporterPath();

            if (directory != null)
            {
                activeProvider = provider;
                open = false;

                break;
            }
        }

        List<File> files = new ArrayList<>();

        for (String path : paths)
        {
            File file = new File(path);

            if (file.exists())
            {
                files.add(file);
            }
        }

        if (files.isEmpty())
        {
            return;
        }

        ImporterContext context = new ImporterContext(files, directory);

        if (this.tryImportBatch(context, activeProvider, open))
        {
            return;
        }

        /* Mixed-format drop: fall back to importing each file individually. */
        if (files.size() > 1)
        {
            IImporter lastMatched = null;
            boolean anyImported = false;

            for (File file : files)
            {
                ImporterContext single = new ImporterContext(List.of(file), directory);

                for (IImporter importer : Importers.getImporters())
                {
                    if (importer.canImport(single))
                    {
                        if (importer.requiresFFmpeg() && !FFMpegUtils.checkFFMPEG())
                        {
                            this.menu.context.notifyError(UIKeys.IMPORTER_FFMPEG_NOTIFICATION);

                            continue;
                        }

                        importer.importFiles(single);
                        lastMatched = importer;
                        anyImported = true;

                        break;
                    }
                }
            }

            if (anyImported)
            {
                if (activeProvider != null)
                {
                    activeProvider.onFilesImported();
                }

                if (lastMatched != null && !lastMatched.reportsCompletion())
                {
                    if (open)
                    {
                        UIUtils.openFolder(context.getDestination(lastMatched));
                    }

                    this.menu.context.notifySuccess(UIKeys.IMPORTER_SUCCESS_NOTIFICATION.format(lastMatched.getName()));
                }
            }
        }
    }

    private boolean tryImportBatch(ImporterContext context, IImportPathProvider activeProvider, boolean open)
    {
        for (IImporter importer : Importers.getImporters())
        {
            if (importer.canImport(context))
            {
                if (importer.requiresFFmpeg() && !FFMpegUtils.checkFFMPEG())
                {
                    this.menu.context.notifyError(UIKeys.IMPORTER_FFMPEG_NOTIFICATION);

                    return true;
                }

                importer.importFiles(context);

                if (activeProvider != null)
                {
                    activeProvider.onFilesImported();
                }

                if (importer.reportsCompletion())
                {
                    return true;
                }

                if (open)
                {
                    UIUtils.openFolder(context.getDestination(importer));
                }

                this.menu.context.notifySuccess(UIKeys.IMPORTER_SUCCESS_NOTIFICATION.format(importer.getName()));

                return true;
            }
        }

        return false;
    }
}
