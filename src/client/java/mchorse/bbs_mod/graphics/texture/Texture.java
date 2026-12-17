package mchorse.bbs_mod.graphics.texture;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.minecraft.client.renderer.texture.TextureHandle;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.GpuFence;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.opengl.GlTexture;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

/**
 * RenderPearl-backed texture managing a {@link GpuTexture}, {@link GpuTextureView}, and {@link GpuSampler}.
 * Works identically on Vulkan and OpenGL; keeps {@link #id} synchronized with the GL handle when OpenGL is active.
 */
public class Texture implements TextureHandle
{
    private static final int DEFAULT_USAGE = GpuTexture.USAGE_TEXTURE_BINDING
        | GpuTexture.USAGE_COPY_DST
        | GpuTexture.USAGE_COPY_SRC
        | GpuTexture.USAGE_RENDER_ATTACHMENT;

    public int id;
    public int target = GL11.GL_TEXTURE_2D;

    public int width;
    public int height;

    private boolean mipmap;
    private int maxMipLevel;
    private boolean clearable;

    private AnimatedTexture parent;
    private TextureFormat format = TextureFormat.RGBA_U8;
    private int filter = GL11.GL_NEAREST;
    private int wrap = GL11.GL_REPEAT;
    private AddressMode wrapMode = AddressMode.REPEAT;

    private GpuTexture gpuTexture;
    private GpuTextureView gpuTextureView;
    private int allocatedWidth;
    private int allocatedHeight;
    private GpuFormat allocatedFormat;
    private int allocatedMipLevels;
    private boolean deleted;

    public static Pixels pixelsFromTexture(Texture texture)
    {
        if (texture == null || !texture.isValid() || texture.width <= 0 || texture.height <= 0)
        {
            return null;
        }

        return pixelsFromGpuTexture(texture.getGpuTexture());
    }

    public static Pixels pixelsFromGpuTexture(GpuTexture gpu)
    {
        if (gpu == null || gpu.isClosed() || (gpu.usage() & GpuTexture.USAGE_COPY_SRC) == 0)
        {
            return null;
        }

        int width = gpu.getWidth(0);
        int height = gpu.getHeight(0);

        if (width <= 0 || height <= 0)
        {
            return null;
        }

        GpuDevice device = RenderSystem.tryGetDevice();

        if (device == null)
        {
            return null;
        }

        int byteSize = width * height * 4;

        try (GpuBuffer staging = device.createBuffer(() -> "bbs_texture_readback", GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_MAP_READ, byteSize))
        {
            CommandEncoder encoder = device.createCommandEncoder();

            encoder.copyTextureToBuffer(gpu, staging, 0L, 0);

            try (GpuFence fence = encoder.createFence())
            {
                encoder.submit();
                fence.awaitCompletion(GpuFence.NO_TIMEOUT);
            }

            try (GpuBufferSlice.MappedView mapped = staging.map(true, false))
            {
                ByteBuffer out = MemoryUtil.memAlloc(byteSize);
                ByteBuffer src = mapped.data().slice(0, byteSize);

                out.put(src);
                out.flip();

                return new Pixels(out, width, height);
            }
        }
    }

    /** Uploads raw tightly-packed bytes matching this texture's current {@link TextureFormat} via RenderPearl. */
    public void uploadRawBytes(ByteBuffer data, int w, int h)
    {
        if (data == null || w <= 0 || h <= 0)
        {
            return;
        }

        this.width = w;
        this.height = h;
        this.ensureAllocated(w, h, 1);

        GpuDevice device = RenderSystem.tryGetDevice();

        if (device == null || this.gpuTexture == null || this.gpuTexture.isClosed())
        {
            return;
        }

        device.createCommandEncoder().writeToTexture(this.gpuTexture, data, 0, 0, 0, w, h, 0);
    }

    public static Texture textureFromPixels(Pixels pixels, int filter)
    {
        Texture texture = new Texture();

        texture.setFilter(filter);
        texture.uploadTexture(pixels);
        texture.unbind();

        return texture;
    }

    public Texture()
    {
        if (!GlState.isOpenGl())
        {
            this.id = GpuTextureRegistry.allocateSyntheticId();
            GpuTextureRegistry.register(this.id, this);
        }
    }

    public GpuTexture getGpuTexture()
    {
        if (!this.deleted && (this.gpuTexture == null || this.gpuTexture.isClosed()))
        {
            this.ensureAllocated(Math.max(1, this.width), Math.max(1, this.height), 1);
        }

        return this.gpuTexture;
    }

    @Override
    public GpuTextureView textureView()
    {
        this.getGpuTexture();

        return this.gpuTextureView;
    }

    @Override
    public GpuSampler sampler()
    {
        FilterMode mode = this.isLinear() ? FilterMode.LINEAR : FilterMode.NEAREST;

        return RenderSystem.getSamplerCache().getSampler(this.wrapMode, this.wrapMode, mode, mode, this.isReallyMipmap());
    }

    public void setParent(AnimatedTexture parent)
    {
        this.parent = parent;
    }

    public AnimatedTexture getParent()
    {
        return this.parent;
    }

    public void setClearable(boolean clearable)
    {
        this.clearable = clearable;
    }

    public boolean isClearable()
    {
        return this.clearable;
    }

    public TextureFormat getFormat()
    {
        return this.format;
    }

    public boolean isMipmap()
    {
        return this.mipmap;
    }

    public boolean isReallyMipmap()
    {
        return this.mipmap && this.maxMipLevel > 0;
    }

    public boolean isValid()
    {
        return !this.deleted && this.id >= 0;
    }

    public void bind()
    {
        ShaderDrawScope.setBoundTexture(0, this);

        if (GlState.isOpenGl())
        {
            this.getGpuTexture();
            GlState._bindTexture(this.id);
        }
    }

    public void bind(int unit)
    {
        ShaderDrawScope.setBoundTexture(unit, this);

        if (GlState.isOpenGl())
        {
            this.getGpuTexture();
            GlState._activeTexture(GL13.GL_TEXTURE0 + unit);
            GlState._bindTexture(this.id);
        }
    }

    public void unbind()
    {
        ShaderDrawScope.setBoundTexture(0, null);

        if (GlState.isOpenGl())
        {
            GlState._bindTexture(0);
        }
    }

    public void unbind(int unit)
    {
        ShaderDrawScope.setBoundTexture(unit, null);

        if (GlState.isOpenGl())
        {
            GlState._activeTexture(GL13.GL_TEXTURE0 + unit);
            GlState._bindTexture(0);
        }
    }

    public void setFormat(TextureFormat format)
    {
        this.format = format;
    }

    public int getFilter()
    {
        return this.filter;
    }

    public boolean isLinear()
    {
        return this.filter == GL11.GL_LINEAR || this.filter == GL11.GL_LINEAR_MIPMAP_NEAREST || this.filter == GL11.GL_LINEAR_MIPMAP_LINEAR;
    }

    public int getParameter(int parameter)
    {
        if (parameter == GL30.GL_TEXTURE_MAX_LEVEL)
        {
            return this.maxMipLevel;
        }

        if (parameter == GL11.GL_TEXTURE_MIN_FILTER || parameter == GL11.GL_TEXTURE_MAG_FILTER)
        {
            return this.filter;
        }

        if (parameter == GL11.GL_TEXTURE_WRAP_S || parameter == GL11.GL_TEXTURE_WRAP_T)
        {
            return this.wrap;
        }

        if (GlState.isOpenGl() && this.id > 0)
        {
            this.bind();

            return GL11.glGetTexParameteri(this.target, parameter);
        }

        return 0;
    }

    public void setFilterMipmap(boolean linear, boolean mipmap)
    {
        int filter = linear ? GL11.GL_LINEAR : GL11.GL_NEAREST;

        this.setFilter(filter);

        if (!this.isMipmap() && mipmap)
        {
            this.generateMipmap();
        }

        this.setParameter(GL30.GL_TEXTURE_MAX_LEVEL, mipmap ? 4 : 0);
    }

    public void setFilter(int filter)
    {
        this.filter = filter;

        if (GlState.isOpenGl() && this.id > 0)
        {
            this.bind();
            GL11.glTexParameteri(this.target, GL11.GL_TEXTURE_MAG_FILTER, filter);
            GL11.glTexParameteri(this.target, GL11.GL_TEXTURE_MIN_FILTER, filter);
        }
    }

    public void setWrap(int mode)
    {
        this.wrap = mode;
        this.wrapMode = mode == GL12.GL_CLAMP_TO_EDGE ? AddressMode.CLAMP_TO_EDGE : AddressMode.REPEAT;

        if (GlState.isOpenGl() && this.id > 0)
        {
            this.bind();
            GL11.glTexParameteri(this.target, GL11.GL_TEXTURE_WRAP_S, mode);
            GL11.glTexParameteri(this.target, GL11.GL_TEXTURE_WRAP_T, mode);
        }
    }

    public void setParameter(int param, int value)
    {
        if (param == GL30.GL_TEXTURE_MAX_LEVEL)
        {
            this.maxMipLevel = value;
        }
        else if (param == GL11.GL_TEXTURE_MIN_FILTER || param == GL11.GL_TEXTURE_MAG_FILTER)
        {
            this.filter = value;
        }
        else if (param == GL11.GL_TEXTURE_WRAP_S || param == GL11.GL_TEXTURE_WRAP_T)
        {
            this.wrap = value;
            this.wrapMode = value == GL12.GL_CLAMP_TO_EDGE ? AddressMode.CLAMP_TO_EDGE : AddressMode.REPEAT;
        }

        if (GlState.isOpenGl() && this.id > 0)
        {
            this.bind();
            GL11.glTexParameteri(this.target, param, value);
        }
    }

    public void delete()
    {
        this.deleted = true;

        if (this.id > 0)
        {
            GpuTextureRegistry.unregister(this.id, this);
        }

        this.releaseGpuResources();
        this.id = -1;
    }

    public void setSize(int width, int height)
    {
        this.width = Math.max(1, width);
        this.height = Math.max(1, height);

        this.ensureAllocated(this.width, this.height, 1);
    }

    public void updateTexture(Pixels pixels)
    {
        this.updateTexture(this.target, pixels);
    }

    public void updateTexture(int target, Pixels pixels)
    {
        this.uploadTexture(target, 0, pixels.width, pixels.height, pixels.getBuffer());
    }

    public void uploadTexture(Pixels pixels)
    {
        this.uploadTexture(this.target, pixels);
    }

    public void uploadTexture(int target, Pixels pixels)
    {
        this.uploadTexture(target, 0, pixels);
    }

    public void uploadTexture(int target, int level, Pixels pixels)
    {
        this.setFormat(pixels.bits == 4 ? TextureFormat.RGBA_U8 : TextureFormat.RGB_U8);
        this.uploadTexture(target, level, pixels.width, pixels.height, pixels.getBuffer());

        pixels.delete();
    }

    public void uploadTexture(int target, int level, int w, int h, ByteBuffer buffer)
    {
        int safeW = Math.max(1, w);
        int safeH = Math.max(1, h);

        if (level == 0)
        {
            this.width = safeW;
            this.height = safeH;

            if (!this.mipmap)
            {
                this.maxMipLevel = 0;
            }

            this.ensureAllocated(safeW, safeH, 1);
        }
        else if (this.gpuTexture == null || this.gpuTexture.isClosed())
        {
            this.ensureAllocated(Math.max(1, this.width), Math.max(1, this.height), level + 1);
        }

        if (buffer == null || this.gpuTexture == null || this.gpuTexture.isClosed())
        {
            return;
        }

        GpuDevice device = RenderSystem.tryGetDevice();

        if (device == null)
        {
            return;
        }

        if (level >= this.gpuTexture.getMipLevels())
        {
            return;
        }

        if (this.format == TextureFormat.RGB_U8)
        {
            ByteBuffer rgba = expandRgbToRgba(buffer, safeW, safeH);

            try
            {
                device.createCommandEncoder().writeToTexture(this.gpuTexture, rgba, level, 0, 0, 0, safeW, safeH);
            }
            finally
            {
                MemoryUtil.memFree(rgba);
            }
        }
        else if (!buffer.isDirect())
        {
            ByteBuffer direct = MemoryUtil.memAlloc(buffer.remaining());

            try
            {
                direct.put(buffer.slice());
                direct.flip();
                device.createCommandEncoder().writeToTexture(this.gpuTexture, direct, level, 0, 0, 0, safeW, safeH);
            }
            finally
            {
                MemoryUtil.memFree(direct);
            }
        }
        else
        {
            device.createCommandEncoder().writeToTexture(this.gpuTexture, buffer.slice(), level, 0, 0, 0, safeW, safeH);
        }
    }

    public void generateMipmap()
    {
        this.mipmap = true;
        this.maxMipLevel = 4;

        if (GlState.isOpenGl() && this.id > 0)
        {
            this.bind();
            GL11.glTexParameteri(this.target, GL30.GL_TEXTURE_MAX_LEVEL, this.allocatedMipLevels > 1 ? this.allocatedMipLevels - 1 : 0);

            if (this.allocatedMipLevels > 1)
            {
                GL30.glGenerateMipmap(this.target);
            }
        }
    }

    private void ensureAllocated(int w, int h, int mipLevels)
    {
        GpuDevice device = RenderSystem.tryGetDevice();

        if (device == null || this.deleted)
        {
            return;
        }

        int safeW = Math.max(1, w);
        int safeH = Math.max(1, h);
        int safeMips = Math.max(1, mipLevels);
        GpuFormat gpuFormat = this.format.gpuFormat;

        if (this.gpuTexture != null && !this.gpuTexture.isClosed()
            && this.allocatedWidth == safeW
            && this.allocatedHeight == safeH
            && this.allocatedFormat == gpuFormat
            && this.allocatedMipLevels == safeMips)
        {
            return;
        }

        if (this.id > 0 && GlState.isOpenGl())
        {
            GpuTextureRegistry.unregister(this.id, this);
        }

        this.releaseGpuResources();

        this.gpuTexture = device.createTexture("bbs_texture", DEFAULT_USAGE, gpuFormat, safeW, safeH, 1, safeMips);
        this.gpuTextureView = device.createTextureView(this.gpuTexture);
        this.allocatedWidth = safeW;
        this.allocatedHeight = safeH;
        this.allocatedFormat = gpuFormat;
        this.allocatedMipLevels = safeMips;

        if (this.gpuTexture instanceof GlTexture gl)
        {
            this.id = gl.glId();
            this.syncLegacyGlParameters();
        }
        else if (this.id <= 0)
        {
            this.id = GpuTextureRegistry.allocateSyntheticId();
        }

        GpuTextureRegistry.register(this.id, this);
    }

    private void syncLegacyGlParameters()
    {
        if (!GlState.isOpenGl() || this.id <= 0)
        {
            return;
        }

        GlState._bindTexture(this.id);
        GL11.glTexParameteri(this.target, GL11.GL_TEXTURE_MAG_FILTER, this.filter);
        GL11.glTexParameteri(this.target, GL11.GL_TEXTURE_MIN_FILTER, this.filter);
        GL11.glTexParameteri(this.target, GL11.GL_TEXTURE_WRAP_S, this.wrap);
        GL11.glTexParameteri(this.target, GL11.GL_TEXTURE_WRAP_T, this.wrap);
        GL11.glTexParameteri(this.target, GL30.GL_TEXTURE_MAX_LEVEL, this.allocatedMipLevels > 1 ? this.maxMipLevel : 0);
    }

    private void releaseGpuResources()
    {
        if (this.gpuTextureView != null)
        {
            if (!this.gpuTextureView.isClosed())
            {
                this.gpuTextureView.close();
            }

            this.gpuTextureView = null;
        }

        if (this.gpuTexture != null)
        {
            if (!this.gpuTexture.isClosed())
            {
                this.gpuTexture.close();
            }

            this.gpuTexture = null;
        }

        this.allocatedWidth = 0;
        this.allocatedHeight = 0;
        this.allocatedFormat = null;
        this.allocatedMipLevels = 0;
    }

    private static ByteBuffer expandRgbToRgba(ByteBuffer rgb, int width, int height)
    {
        int pixels = width * height;
        ByteBuffer rgba = MemoryUtil.memAlloc(pixels * 4);
        ByteBuffer src = rgb.slice();

        for (int i = 0; i < pixels; i++)
        {
            rgba.put(src.get());
            rgba.put(src.get());
            rgba.put(src.get());
            rgba.put((byte) 0xFF);
        }

        rgba.flip();

        return rgba;
    }
}
