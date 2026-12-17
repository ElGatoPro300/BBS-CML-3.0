package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.graphics.texture.TextureUploadState;
import mchorse.bbs_mod.mixin.client.GameRendererAccessor;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.views.FilmPreviewCanvas;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockEditorMenu;
import mchorse.bbs_mod.ui.morphing.UIMorphingPanel;
import mchorse.bbs_mod.ui.structurepicker.UIStructurePickerMenu;
import mchorse.bbs_mod.utils.VideoRecorder;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.pipeline.MainTarget;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import org.slf4j.Logger;

/**
 * Manages the custom-size export/preview framebuffer, texture readback,
 * and deferred export-frame callbacks for {@link BBSRendering}.
 */
final class BBSRenderingFramebuffer
{
    private static final Logger LOGGER = LogUtils.getLogger();

    private boolean customSize;
    private int width;
    private int height;

    private boolean toggleFramebuffer;
    private RenderTarget framebuffer;
    private RenderTarget clientFramebuffer;
    private Texture texture;

    private Runnable pendingExportResolutionAction;

    int getVideoWidth()
    {
        return this.width == 0 ? BBSSettings.videoSettings.width.get() : this.width;
    }

    int getVideoHeight()
    {
        return this.height == 0 ? BBSSettings.videoSettings.height.get() : this.height;
    }

    boolean canReplaceFramebuffer()
    {
        return this.customSize && BBSRendering.renderingWorld && !FilmPreviewCanvas.usesWindowTarget();
    }

    boolean hasPendingExportAction()
    {
        return this.pendingExportResolutionAction != null;
    }

    boolean isCustomSize()
    {
        return this.customSize;
    }

    /**
     * How the film preview of a shader pack differs from the film. It draws into the target of the window with the projection of the film, and then shows
     * that target at the size of the film. What is measured in pixels (an outline) is measured in the pixels of the film without a pack, so with one it
     * has to be as long, on screen, as that many pixels of the film: on each axis, the pixels of the target per pixel of the film.
     *
     * @return the pixels of the target per pixel of the film, on x and on y (1, 1 when the target is the film)
     */
    float[] previewStretch(int targetWidth, int targetHeight)
    {
        if (!this.customSize || targetWidth <= 0 || targetHeight <= 0 || !FilmPreviewCanvas.usesWindowTarget() || SecondarySceneRenderer.get().isRendering())
        {
            return new float[] {1F, 1F};
        }

        return new float[] {
            targetWidth / (float) Math.max(1, this.getVideoWidth()),
            targetHeight / (float) Math.max(1, this.getVideoHeight())
        };
    }

    void setCustomSize(boolean customSize, int w, int h)
    {
        LOGGER.debug("[BBS film] setCustomSize customSize={} w={} h={} (stored width/height will be {})",
            customSize, w, h, customSize ? w + "/" + h : "0/0");
        this.customSize = customSize;
        this.width = !customSize ? 0 : w;
        this.height = !customSize ? 0 : h;

        if (!customSize)
        {
            this.resizeExtraFramebuffers();
        }
    }

    Texture getTexture()
    {
        if (this.texture == null)
        {
            this.texture = new Texture();
            this.texture.setFormat(TextureFormat.RGB_U8);
            this.texture.setFilter(GL11.GL_NEAREST);
        }

        return this.texture;
    }

    RenderTarget getFramebuffer()
    {
        return this.framebuffer;
    }

    void setupFramebuffer()
    {
        Window window = Minecraft.getInstance().getWindow();

        this.framebuffer = new MainTarget(window.getWidth(), window.getHeight());
    }

    void resizeExtraFramebuffers()
    {
        /* In 26.3, extra framebuffers are managed dynamically by the pipeline/frame graph. */
    }

    void resizeFramebuffer(RenderTarget framebuffer)
    {
        if (framebuffer == null)
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        int w = mc.getWindow().getWidth();
        int h = mc.getWindow().getHeight();

        if (framebuffer.width == w && framebuffer.height == h)
        {
            return;
        }

        framebuffer.resize(w, h);
    }

    void toggleFramebuffer(boolean toggleFramebuffer)
    {
        if (toggleFramebuffer == this.toggleFramebuffer)
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        Window window = mc.getWindow();

        this.toggleFramebuffer = toggleFramebuffer;

        if (toggleFramebuffer)
        {
            int w = mc.getWindow().getWidth();
            int h = mc.getWindow().getHeight();

            this.resizeExtraFramebuffers();

            if (this.framebuffer.width != w || this.framebuffer.height != h)
            {
                this.framebuffer.resize(w, h);
            }

            this.clientFramebuffer = mc.gameRenderer.mainRenderTarget();
            this.reassignFramebuffer(this.framebuffer);
        }
        else
        {
            this.reassignFramebuffer(this.clientFramebuffer);

            UIBaseMenu currentMenu = UIScreen.getCurrentMenu();
            boolean previewPanelShowing = currentMenu instanceof UIModelBlockEditorMenu
                || currentMenu instanceof UIStructurePickerMenu
                || currentMenu instanceof UIDashboard dashboard
                && (dashboard.getPanels().panel instanceof UIFilmPanel
                    || dashboard.getPanels().panel instanceof UIMorphingPanel);

            if (!previewPanelShowing && this.framebuffer.getColorTexture() != null)
            {
                try (RenderPassState state = new RenderPassState())
                {
                    Framebuffer.blitMinecraft(this.framebuffer, this.clientFramebuffer);
                }
            }

            BBSRendering.clearTextureUnit0();
        }
    }

    void onRenderBeforeScreen()
    {
        Texture tex = this.getTexture();
        VideoRecorder recorder = BBSModClient.getVideoRecorder();
        RenderTarget source = this.toggleFramebuffer ? this.framebuffer : Minecraft.getInstance().gameRenderer.mainRenderTarget();
        int textureWidth = source.width;
        int textureHeight = source.height;
        boolean resize = tex.width != textureWidth || tex.height != textureHeight;
        boolean copy = this.customSize || UIScreen.getCurrentMenu() != null || recorder.isRecording();

        if (resize || copy)
        {
            try (TextureUploadState textures = new TextureUploadState())
            {
                tex.bind();

                if (resize)
                {
                    tex.setSize(textureWidth, textureHeight);
                }

                if (copy)
                {
                    if (!GlState.isOpenGl())
                    {
                        GpuDevice device = RenderSystem.tryGetDevice();
                        GpuTexture srcTex = source.getColorTexture();
                        GpuTexture dstTex = texture.getGpuTexture();

                        if (device != null && srcTex != null && !srcTex.isClosed() && dstTex != null && !dstTex.isClosed())
                        {
                            device.createCommandEncoder().copyTextureToTexture(srcTex, dstTex, 0, 0, 0, 0, 0, textureWidth, textureHeight);
                        }
                    }
                    else
                    {
                        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);

                        try
                        {
                            /* Render passes may leave another target bound for reading, including the previous GUI frame. */
                            GlState._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, Framebuffer.getMinecraftId(source));
                            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, textureWidth, textureHeight);
                        }
                        finally
                        {
                            GlState._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
                        }
                    }
                }

            }
        }

        if (recorder.isRecording() && BBSRendering.canRender)
        {
            recorder.recordFrame();
        }

        this.toggleFramebuffer(false);

        if (this.pendingExportResolutionAction != null)
        {
            Runnable action = this.pendingExportResolutionAction;

            this.pendingExportResolutionAction = null;
            Minecraft.getInstance().execute(action);
        }
    }

    void scheduleAfterNextExportFrame(Runnable action)
    {
        this.pendingExportResolutionAction = action;
    }

    private void reassignFramebuffer(RenderTarget framebuffer)
    {
        ((GameRendererAccessor) Minecraft.getInstance().gameRenderer).bbs$setMainRenderTarget(framebuffer);
    }
}
