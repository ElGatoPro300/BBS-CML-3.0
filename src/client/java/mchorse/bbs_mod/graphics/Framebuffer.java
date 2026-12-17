package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.mixin.client.GpuDeviceAccessor;

import org.joml.Vector4f;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.opengl.FrameBufferAttachment;
import com.mojang.renderpearl.backend.opengl.GlDevice;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.ArrayList;
import java.util.List;

public class Framebuffer
{
    private static final float[] CLEAR_COLOR = {0F, 0F, 0F, 0F};
    private static final Vector4f CLEAR_VEC = new Vector4f(0F, 0F, 0F, 0F);
    private static final ThreadLocal<Framebuffer> BOUND = new ThreadLocal<>();
    private static final ThreadLocal<RenderTarget> BOUND_MINECRAFT = new ThreadLocal<>();

    public static Framebuffer current()
    {
        return BOUND.get();
    }

    public static RenderTarget currentMinecraft()
    {
        return BOUND_MINECRAFT.get();
    }

    public static void unbindCurrent()
    {
        BOUND.remove();
        BOUND_MINECRAFT.remove();
        GlState.resetViewport();
    }

    /** Restores tracked framebuffer bindings after a scoped offscreen pass on non-OpenGL backends. */
    public static void restoreBinding(Framebuffer framebuffer, RenderTarget minecraftTarget)
    {
        if (framebuffer != null)
        {
            BOUND_MINECRAFT.remove();
            BOUND.set(framebuffer);
        }
        else if (minecraftTarget != null)
        {
            BOUND.remove();
            BOUND_MINECRAFT.set(minecraftTarget);
        }
        else
        {
            BOUND.remove();
            BOUND_MINECRAFT.remove();
        }
    }

    public int id;
    public List<Texture> textures = new ArrayList<>();
    public final List<Renderbuffer> renderbuffers = new ArrayList<>();

    private final List<Integer> attachments = new ArrayList<>();
    private int[] activeDrawBuffers;
    private boolean deleteTextures;
    private boolean advancedClearing;

    public static void bindMinecraft(RenderTarget framebuffer)
    {
        BOUND.remove();

        if (framebuffer == null)
        {
            BOUND_MINECRAFT.remove();
            GlState.resetViewport();
        }
        else
        {
            BOUND_MINECRAFT.set(framebuffer);
            GlState._viewport(0, 0, framebuffer.width, framebuffer.height);
        }

        if (!GlState.isOpenGl() || framebuffer == null)
        {
            return;
        }

        int target = getMinecraftId(framebuffer);
        GlState._glBindFramebuffer(GL30.GL_FRAMEBUFFER, target);
    }

    /** Copies or scales the color of one engine render target into another. */
    public static void blitMinecraft(RenderTarget source, RenderTarget target)
    {
        if (!GlState.isOpenGl())
        {
            GpuDevice device = RenderSystem.tryGetDevice();

            if (device != null && source.getColorTexture() != null && target.getColorTexture() != null
                && source.width == target.width && source.height == target.height)
            {
                device.createCommandEncoder().copyTextureToTexture(
                    source.getColorTexture(), target.getColorTexture(),
                    0, 0, 0, 0, 0, source.width, source.height
                );
            }

            return;
        }

        GlDevice backend = (GlDevice) ((GpuDeviceAccessor) RenderSystem.getDevice()).bbs$getBackend();
        int read = backend.frameBufferCache().getFbo(backend.directStateAccess(), List.of((FrameBufferAttachment) source.getColorTexture()), null);
        int draw = backend.frameBufferCache().getFbo(backend.directStateAccess(), List.of((FrameBufferAttachment) target.getColorTexture()), null);

        GlState._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        GlState._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        GL30.glBlitFramebuffer(0, 0, source.width, source.height, 0, 0, target.width, target.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
    }

    /** Resolves the engine target without changing GL bindings or the viewport. */
    public static int getMinecraftId(RenderTarget framebuffer)
    {
        if (!GlState.isOpenGl())
        {
            return 0;
        }

        GlDevice backend = (GlDevice) ((GpuDeviceAccessor) RenderSystem.getDevice()).bbs$getBackend();

        return backend.frameBufferCache().getFbo(backend.directStateAccess(),
            List.of((FrameBufferAttachment) framebuffer.getColorTexture()),
            (FrameBufferAttachment) framebuffer.getDepthTexture());
    }

    public Framebuffer()
    {
        this.id = GlState.isOpenGl() ? GL30.glGenFramebuffers() : 0;
    }

    public Framebuffer enableAdvancedClearing()
    {
        this.advancedClearing = true;

        return this;
    }

    public Framebuffer deleteTextures()
    {
        this.deleteTextures = true;

        return this;
    }

    public Texture getMainTexture()
    {
        return this.textures.get(0);
    }

    public GpuTexture getColorTexture()
    {
        for (Texture texture : this.textures)
        {
            if (texture.getFormat().isColor())
            {
                return texture.getGpuTexture();
            }
        }

        return null;
    }

    public GpuTextureView getColorTextureView()
    {
        for (Texture texture : this.textures)
        {
            if (texture.getFormat().isColor())
            {
                return texture.textureView();
            }
        }

        return null;
    }

    public List<GpuTextureView> getColorTextureViews()
    {
        List<GpuTextureView> all = new ArrayList<>();

        for (Texture texture : this.textures)
        {
            if (texture.getFormat().isColor())
            {
                GpuTextureView view = texture.textureView();

                if (view != null && !view.isClosed())
                {
                    all.add(view);
                }
            }
        }

        if (this.activeDrawBuffers == null || this.activeDrawBuffers.length == 0)
        {
            return all;
        }

        List<GpuTextureView> selected = new ArrayList<>(this.activeDrawBuffers.length);

        for (int attachment : this.activeDrawBuffers)
        {
            int index = attachment - GL30.GL_COLOR_ATTACHMENT0;

            if (index >= 0 && index < all.size())
            {
                selected.add(all.get(index));
            }
        }

        return selected.isEmpty() ? all : selected;
    }

    public GpuTexture getDepthTexture()
    {
        for (Texture texture : this.textures)
        {
            if (texture.getFormat().isDepth())
            {
                return texture.getGpuTexture();
            }
        }

        for (Renderbuffer renderbuffer : this.renderbuffers)
        {
            GpuTexture depth = renderbuffer.getGpuTexture();

            if (depth != null)
            {
                return depth;
            }
        }

        return null;
    }

    public GpuTextureView getDepthTextureView()
    {
        for (Texture texture : this.textures)
        {
            if (texture.getFormat().isDepth())
            {
                return texture.textureView();
            }
        }

        for (Renderbuffer renderbuffer : this.renderbuffers)
        {
            GpuTextureView depth = renderbuffer.getGpuTextureView();

            if (depth != null)
            {
                return depth;
            }
        }

        return null;
    }

    /**
     * Attach a texture as one of the attachment buffers
     */
    public Framebuffer attach(Texture texture, int attachment)
    {
        this.textures.add(texture);
        this.attachments.add(attachment);

        if (GlState.isOpenGl())
        {
            this.bind();
            texture.bind();
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, attachment, texture.target, texture.id, 0);
        }

        return this;
    }

    /**
     * Attach a renderbuffer as one of the attachment buffers
     */
    public void attach(Renderbuffer renderbuffer)
    {
        this.renderbuffers.add(renderbuffer);

        if (GlState.isOpenGl())
        {
            renderbuffer.bind();
            GL30.glFramebufferRenderbuffer(GL30.GL_FRAMEBUFFER, renderbuffer.target, GL30.GL_RENDERBUFFER, renderbuffer.id);
        }
    }

    public void attachments(int count)
    {
        int[] attachments = new int[count];

        for (int i = 0; i < count; i++)
        {
            attachments[i] = GL30.GL_COLOR_ATTACHMENT0 + i;
        }

        this.attachments(attachments);
    }

    public void attachments(int... attachments)
    {
        this.activeDrawBuffers = attachments == null || attachments.length == 0 ? null : attachments.clone();

        if (GlState.isOpenGl())
        {
            GL30.glDrawBuffers(attachments);
        }
    }

    public void applyClear()
    {
        this.apply();
        this.clear();
    }

    public void apply()
    {
        Texture texture = this.getMainTexture();

        this.bind();
        GlState._viewport(0, 0, texture.width, texture.height);
    }

    public void clear()
    {
        if (!GlState.isOpenGl())
        {
            GpuDevice device = RenderSystem.tryGetDevice();

            if (device == null)
            {
                return;
            }

            CommandEncoder encoder = device.createCommandEncoder();

            for (Texture texture : this.textures)
            {
                if (this.advancedClearing && !texture.isClearable())
                {
                    continue;
                }

                GpuTexture gpu = texture.getGpuTexture();

                if (gpu == null || gpu.isClosed())
                {
                    continue;
                }

                if (texture.getFormat().isColor())
                {
                    encoder.clearColorTexture(gpu, CLEAR_VEC);
                }
                else
                {
                    encoder.clearDepthTexture(gpu, DepthConvention.FARTHEST);
                }
            }

            if (!this.advancedClearing)
            {
                for (Renderbuffer renderbuffer : this.renderbuffers)
                {
                    GpuTexture depth = renderbuffer.getGpuTexture();

                    if (depth != null && !depth.isClosed())
                    {
                        encoder.clearDepthTexture(depth, DepthConvention.FARTHEST);
                    }
                }
            }

            return;
        }

        if (this.advancedClearing)
        {
            int i = 0;

            for (Texture texture : this.textures)
            {
                if (texture.getFormat().isColor())
                {
                    if (texture.isClearable())
                    {
                        GL30.glClearBufferfv(GL30.GL_COLOR, i, CLEAR_COLOR);
                    }

                    i += 1;
                }
                else if (texture.isClearable())
                {
                    DepthConvention.clearDepthAttachment();
                }
            }
        }
        else
        {
            DepthConvention.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        }
    }

    public void bind()
    {
        BOUND_MINECRAFT.remove();
        BOUND.set(this);

        if (GlState.isOpenGl())
        {
            GlState._glBindFramebuffer(GL30.GL_FRAMEBUFFER, this.id);
        }
    }

    public void unbind()
    {
        if (BOUND.get() == this)
        {
            BOUND.remove();
        }

        if (GlState.isOpenGl())
        {
            GlState._glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        }
    }

    public void resize(int w, int h)
    {
        boolean openGl = GlState.isOpenGl();

        if (openGl && this.id > 0)
        {
            this.bind();
        }

        for (int i = 0; i < this.textures.size(); i++)
        {
            Texture texture = this.textures.get(i);
            int previousId = texture.id;

            texture.setSize(w, h);

            if (openGl && this.id > 0 && texture.id != previousId && i < this.attachments.size())
            {
                GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, this.attachments.get(i), texture.target, texture.id, 0);
            }
        }

        for (Renderbuffer renderbuffer : this.renderbuffers)
        {
            renderbuffer.resize(w, h);
        }
    }

    public void delete()
    {
        if (GlState.isOpenGl() && this.id > 0)
        {
            GlState._glDeleteFramebuffers(this.id);
        }

        if (this.deleteTextures)
        {
            for (Texture texture : this.textures)
            {
                texture.delete();
            }
        }

        for (Renderbuffer renderbuffer : this.renderbuffers)
        {
            renderbuffer.delete();
        }

        this.textures.clear();
        this.attachments.clear();
        this.renderbuffers.clear();
        this.id = -1;
    }
}
