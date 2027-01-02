package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.graphics.texture.Texture;

import org.joml.Vector4f;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;

import java.util.ArrayList;
import java.util.List;

public class Framebuffer
{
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

    /** Restores tracked framebuffer bindings after a scoped offscreen pass. */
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
            GlState.viewport(0, 0, framebuffer.width, framebuffer.height);
        }
    }

    /** Copies the color of one engine render target into another. */
    public static void blitMinecraft(RenderTarget source, RenderTarget target)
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
    }

    public Framebuffer()
    {
        this.id = 0;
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

        for (int index : this.activeDrawBuffers)
        {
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
    public Framebuffer attach(Texture texture)
    {
        this.textures.add(texture);

        return this;
    }

    /** The place comes from the order they are attached in. */
    public Framebuffer attach(Texture texture, int place)
    {
        return this.attach(texture);
    }

    /**
     * Attach a renderbuffer as one of the attachment buffers
     */
    public void attach(Renderbuffer renderbuffer)
    {
        this.renderbuffers.add(renderbuffer);
    }

    public void attachments(int count)
    {
        int[] attachments = new int[count];

        for (int i = 0; i < count; i++)
        {
            attachments[i] = i;
        }

        this.selectAttachments(attachments);
    }

    /** Limits the draws that follow to the color attachments of these indices (none for every one). */
    public void selectAttachments(int... attachments)
    {
        this.activeDrawBuffers = attachments == null || attachments.length == 0 ? null : attachments.clone();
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
        GlState.viewport(0, 0, texture.width, texture.height);
    }

    public void clear()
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
    }

    public void bind()
    {
        BOUND_MINECRAFT.remove();
        BOUND.set(this);
    }

    public void unbind()
    {
        if (BOUND.get() == this)
        {
            BOUND.remove();
        }
    }

    public void resize(int w, int h)
    {
        for (int i = 0; i < this.textures.size(); i++)
        {
            this.textures.get(i).setSize(w, h);
        }

        for (Renderbuffer renderbuffer : this.renderbuffers)
        {
            renderbuffer.resize(w, h);
        }
    }

    public void delete()
    {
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
        this.renderbuffers.clear();
        this.id = -1;
    }
}
