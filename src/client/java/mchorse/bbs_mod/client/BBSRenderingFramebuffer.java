package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.graphics.texture.TextureUploadState;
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

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.WindowFramebuffer;
import net.minecraft.client.util.Window;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.logging.LogUtils;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import org.slf4j.Logger;

import java.util.HashSet;
import java.util.Set;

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
    private Framebuffer framebuffer;
    private Framebuffer clientFramebuffer;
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

    Framebuffer getFramebuffer()
    {
        return this.framebuffer;
    }

    void setupFramebuffer()
    {
        Window window = MinecraftClient.getInstance().getWindow();

        this.framebuffer = new WindowFramebuffer(window.getFramebufferWidth(), window.getFramebufferHeight());
    }

    void resizeExtraFramebuffers()
    {
        Set<Framebuffer> buffers = new HashSet<>();
        MinecraftClient mc = MinecraftClient.getInstance();

        buffers.add(mc.worldRenderer.getEntityOutlinesFramebuffer());
        buffers.add(mc.worldRenderer.getTranslucentFramebuffer());
        buffers.add(mc.worldRenderer.getEntityFramebuffer());
        buffers.add(mc.worldRenderer.getParticlesFramebuffer());
        buffers.add(mc.worldRenderer.getWeatherFramebuffer());
        buffers.add(mc.worldRenderer.getCloudsFramebuffer());

        for (Framebuffer buffer : buffers)
        {
            this.resizeFramebuffer(buffer);
        }
    }

    void resizeFramebuffer(Framebuffer framebuffer)
    {
        if (framebuffer == null)
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        int w = mc.getWindow().getFramebufferWidth();
        int h = mc.getWindow().getFramebufferHeight();

        if (framebuffer.textureWidth == w && framebuffer.textureHeight == h)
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

        MinecraftClient mc = MinecraftClient.getInstance();
        Window window = mc.getWindow();

        this.toggleFramebuffer = toggleFramebuffer;

        if (toggleFramebuffer)
        {
            int w = mc.getWindow().getFramebufferWidth();
            int h = mc.getWindow().getFramebufferHeight();

            this.resizeExtraFramebuffers();

            if (this.framebuffer.textureWidth != w || this.framebuffer.textureHeight != h)
            {
                this.framebuffer.resize(w, h);
            }

            this.clientFramebuffer = mc.getFramebuffer();
            this.reassignFramebuffer(this.framebuffer);
        }
        else
        {
            this.reassignFramebuffer(this.clientFramebuffer);

            if (this.width != 0)
            {
                UIBaseMenu currentMenu = UIScreen.getCurrentMenu();
                boolean previewPanelShowing = currentMenu instanceof UIModelBlockEditorMenu
                    || currentMenu instanceof UIStructurePickerMenu
                    || currentMenu instanceof UIDashboard dashboard
                    && (dashboard.getPanels().panel instanceof UIFilmPanel
                        || dashboard.getPanels().panel instanceof UIMorphingPanel);

                if (!previewPanelShowing)
                {
                    this.blitToClientFramebuffer();
                }
            }

            BBSRendering.clearTextureUnit0();
        }
    }

    void onRenderBeforeScreen()
    {
        Texture tex = this.getTexture();
        VideoRecorder recorder = BBSModClient.getVideoRecorder();
        Framebuffer source = MinecraftClient.getInstance().getFramebuffer();
        int textureWidth = source.textureWidth;
        int textureHeight = source.textureHeight;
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
                    int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);

                    try
                    {
                        /* Render passes may leave another target bound for reading, including the previous GUI frame. */
                        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, mchorse.bbs_mod.graphics.Framebuffer.getMinecraftId(source));
                        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, textureWidth, textureHeight);
                    }
                    finally
                    {
                        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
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
            MinecraftClient.getInstance().execute(action);
        }
    }

    void scheduleAfterNextExportFrame(Runnable action)
    {
        this.pendingExportResolutionAction = action;
    }

    private void blitToClientFramebuffer()
    {
        if (this.framebuffer == null || this.clientFramebuffer == null)
        {
            return;
        }

        int prevRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);

        try
        {
            if (scissor)
            {
                GlStateManager._disableScissorTest();
            }

            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, mchorse.bbs_mod.graphics.Framebuffer.getMinecraftId(this.framebuffer));
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, mchorse.bbs_mod.graphics.Framebuffer.getMinecraftId(this.clientFramebuffer));
            GL30.glBlitFramebuffer(
                0, 0, this.framebuffer.textureWidth, this.framebuffer.textureHeight,
                0, 0, this.clientFramebuffer.textureWidth, this.clientFramebuffer.textureHeight,
                GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR
            );
        }
        finally
        {
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);

            if (scissor)
            {
                GlStateManager._enableScissorTest();
            }
        }
    }

    private void reassignFramebuffer(Framebuffer framebuffer)
    {
        MinecraftClient.getInstance().framebuffer = framebuffer;
    }
}
