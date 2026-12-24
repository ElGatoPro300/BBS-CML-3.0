package mchorse.bbs_mod.ui.framework;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.discord.DiscordPresenceManager;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.importers.IImportPathProvider;
import mchorse.bbs_mod.importers.ImporterContext;
import mchorse.bbs_mod.importers.Importers;
import mchorse.bbs_mod.importers.types.IImporter;
import mchorse.bbs_mod.mixin.client.GameRendererAccessor;
import mchorse.bbs_mod.mixin.client.MouseAccessor;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.IFileDropListener;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.ui.utils.keys.SdlInput;
import mchorse.bbs_mod.utils.FFMpegUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;

import net.fabricmc.fabric.api.client.rendering.v1.level.AbstractLevelRenderContext;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.chat.Component;

import org.joml.Matrix4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class UIScreen extends Screen implements IFileDropListener
{
    private UIBaseMenu menu;
    private UIRenderingContext context;

    private final UIScreenScale scale = new UIScreenScale();
    private GuiGraphicsExtractor pendingContext;
    private int pendingMouseX;
    private int pendingMouseY;
    private float pendingTransition;

    public static void open(UIBaseMenu menu)
    {
        /* setScreenAndShow forces an immediate frame without the level, which shows as a black flash. */
        Minecraft.getInstance().gui.setScreen(new UIScreen(Component.empty(), menu));
    }

    public static UIBaseMenu getCurrentMenu()
    {
        Screen currentScreen = Minecraft.getInstance().gui.screen();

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
        this.context = new UIRenderingContext(new GuiGraphicsExtractor(mc, new GuiRenderState(), mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight()));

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

    public void renderInWorld(AbstractLevelRenderContext context)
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
        this.pendingContext = null;
        this.scale.close(this.minecraft);

        super.removed();

        this.menu.onClose(null);
        DiscordPresenceManager.INSTANCE.onBbsUiClosed();

        if (this.menu.canHideHUD() && this.minecraft.gui.hud.isHidden())
        {
            this.minecraft.gui.hud.toggle();
        }
    }

    @Override
    public void added()
    {
        this.scale.open(this.minecraft);

        super.added();

        this.menu.onOpen(null);
        DiscordPresenceManager.INSTANCE.onBbsUiOpened(this.menu);

        if (this.menu.canHideHUD() && !this.minecraft.gui.hud.isHidden())
        {
            this.minecraft.gui.hud.toggle();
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
    public void resize(int width, int height)
    {
        this.scale.refresh(this.minecraft);
        super.resize(width, height);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled)
    {
        return this.menu.mouseClicked((int) click.x(), (int) click.y(), SdlInput.toButton(click.button()));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount)
    {
        return this.menu.mouseScrolled((int) mouseX, (int) mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent click)
    {
        return this.menu.mouseReleased((int) click.x(), (int) click.y(), SdlInput.toButton(click.button()));
    }

    @Override
    public boolean keyPressed(KeyEvent input)
    {
        return this.menu.handleKey(SdlInput.toKey(input.key()), input.key(), BBSRendering.lastAction, SdlInput.toModifiers(input.modifiers()));
    }

    @Override
    public boolean keyReleased(KeyEvent input)
    {
        return this.menu.handleKey(SdlInput.toKey(input.key()), input.key(), InputCodes.RELEASE, SdlInput.toModifiers(input.modifiers()));
    }

    @Override
    public boolean charTyped(CharacterEvent input)
    {
        this.menu.handleTextInput((char) input.codepoint());

        return true;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor context)
    {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor context)
    {
        int mouseX = (int) (((MouseAccessor) this.minecraft.mouseHandler).bbs$getX() * this.width / this.minecraft.getWindow().getScreenWidth());
        int mouseY = (int) (((MouseAccessor) this.minecraft.mouseHandler).bbs$getY() * this.height / this.minecraft.getWindow().getScreenHeight());

        if (BBSModClient.getWindows().inputHandle() != 0L)
        {
            mouseX = -10000;
            mouseY = -10000;
        }

        super.extractRenderState(context);

        this.pendingContext = context;
        this.pendingMouseX = mouseX;
        this.pendingMouseY = mouseY;
        this.pendingTransition = this.minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    public void renderPendingMenu()
    {
        GuiGraphicsExtractor context = this.pendingContext;
        this.pendingContext = null;

        if (context == null || this.minecraft.gui.screen() != this || this.minecraft.gui.overlay() != null)
        {
            return;
        }

        BBSModClient.getTextures().getModelPreviews().beginFrame();

        this.context.batcher.setContext(context);
        this.menu.context.setTransition(this.pendingTransition);
        try (RenderPassState state = new RenderPassState())
        {
            MatrixStackUtils.cacheMatrices();
            try
            {
                Framebuffer.bindMinecraft(this.minecraft.gameRenderer.mainRenderTarget());
                BBSRendering.setProjectionMatrix(DepthConvention.ortho(new Matrix4f(), 0F, this.menu.width, this.menu.height, 0F, -1000F, 1000F), ProjectionType.ORTHOGRAPHIC);
                RenderSystem.setShaderFog(((GameRendererAccessor) this.minecraft.gameRenderer).bbs$getFogRenderer().getBuffer(FogRenderer.FogMode.NONE));
                this.menu.renderMenu(this.context, this.pendingMouseX, this.pendingMouseY);
                this.menu.context.render.executeRunnables();
                this.context.batcher.flush();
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
