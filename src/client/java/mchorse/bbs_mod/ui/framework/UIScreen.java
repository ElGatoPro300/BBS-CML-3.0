package mchorse.bbs_mod.ui.framework;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.discord.DiscordPresenceManager;
import mchorse.bbs_mod.importers.IImportPathProvider;
import mchorse.bbs_mod.importers.ImporterContext;
import mchorse.bbs_mod.importers.Importers;
import mchorse.bbs_mod.importers.types.IImporter;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.IFileDropListener;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.FFMpegUtils;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class UIScreen extends Screen implements IFileDropListener
{
    private UIBaseMenu menu;
    private double horizontalScroll;
    private UIRenderingContext context;

    private final UIScreenScale scale = new UIScreenScale();

    public static void open(UIBaseMenu menu)
    {
        Minecraft.getInstance().setScreen(new UIScreen(Component.empty(), menu));
    }

    public static UIBaseMenu getCurrentMenu()
    {
        Screen currentScreen = Minecraft.getInstance().screen;

        if (currentScreen instanceof UIScreen uiScreen)
        {
            return uiScreen.menu;
        }

        return null;
    }

    public UIScreen(Component title, UIBaseMenu menu)
    {
        super(title);

        Minecraft mc = Minecraft.getInstance();

        this.menu = menu;
        this.context = new UIRenderingContext(new GuiGraphics(mc, mc.renderBuffers().bufferSource()));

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
        this.scale.refresh(this.minecraft);

        this.menu.update();
    }

    public void renderInWorld(WorldRenderContext context)
    {
        this.menu.renderInWorld(context);
    }

    @Override
    public void onFilesDrop(List<Path> paths)
    {
        super.onFilesDrop(paths);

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
        this.scale.close(this.minecraft);

        super.removed();

        this.menu.onClose(null);
        DiscordPresenceManager.INSTANCE.onBbsUiClosed();

        if (this.menu.canHideHUD())
        {
            Minecraft.getInstance().options.hideGui = false;
        }
    }

    @Override
    public void added()
    {
        this.scale.open(Minecraft.getInstance());

        super.added();

        this.menu.onOpen(null);
        DiscordPresenceManager.INSTANCE.onBbsUiOpened(this.menu);

        if (this.menu.canHideHUD())
        {
            Minecraft.getInstance().options.hideGui = true;
        }
    }

    @Override
    public boolean isPauseScreen()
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
    public void resize(Minecraft client, int width, int height)
    {
        if (this.scale.refresh(client))
        {
            return;
        }

        super.resize(client, width, height);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button)
    {
        return this.menu.mouseClicked((int) mouseX, (int) mouseY, button);
    }

    /** The game only gives the vertical scroll to a screen: {@code MouseMixin} leaves the horizontal one here right before. */
    public void setHorizontal(double horizontal)
    {
        this.horizontalScroll = horizontal;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double verticalAmount)
    {
        return this.menu.mouseScrolled((int) mouseX, (int) mouseY, this.horizontalScroll, verticalAmount);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button)
    {
        return this.menu.mouseReleased((int) mouseX, (int) mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers)
    {
        return this.menu.handleKey(keyCode, scanCode, BBSRendering.lastAction, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers)
    {
        return this.menu.handleKey(keyCode, scanCode, GLFW.GLFW_RELEASE, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers)
    {
        this.menu.handleTextInput(chr);

        return true;
    }

    @Override
    public void renderBackground(GuiGraphics context)
    {}

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta)
    {
        if (BBSModClient.getWindows().inputHandle() != 0L)
        {
            mouseX = -10000;
            mouseY = -10000;
        }

        super.render(context, mouseX, mouseY, delta);

        BBSModClient.getTextures().getModelPreviews().beginFrame();

        this.menu.context.setTransition(this.minecraft.getFrameTime());
        this.menu.renderMenu(this.context, mouseX, mouseY);
        this.menu.context.render.executeRunnables();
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
