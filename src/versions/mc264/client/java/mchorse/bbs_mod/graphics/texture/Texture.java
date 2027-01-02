package mchorse.bbs_mod.graphics.texture;

import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.minecraft.client.renderer.texture.TextureHandle;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.GpuFence;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;

import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.HashSet;
import java.util.Set;

/**
 * RenderPearl-backed texture managing a {@link GpuTexture}, {@link GpuTextureView}, and {@link GpuSampler}.
 */
public class Texture implements TextureHandle
{
    private static final int DEFAULT_USAGE = GpuTexture.USAGE_TEXTURE_BINDING
        | GpuTexture.USAGE_COPY_DST
        | GpuTexture.USAGE_COPY_SRC
        | GpuTexture.USAGE_RENDER_ATTACHMENT;

    /** The largest image whose pixels are looked at for translucent ones, so an upload stays quick. */
    private static final int MAX_LOOKED_AT = 4096 * 4096;
    /** The textures known to have no translucent pixel, by id. Render thread only. */
    private static final Set<Integer> WITHOUT_TRANSLUCENCY = new HashSet<>();

    public int id;

    public int width;
    public int height;

    private boolean mipmap;
    private int maxMipLevel;
    private boolean clearable;

    private AnimatedTexture parent;
    private TextureFormat format = TextureFormat.RGBA_U8;
    private FilterMode filter = FilterMode.NEAREST;
    private AddressMode wrap = AddressMode.REPEAT;

    private GpuTexture gpuTexture;
    private GpuTextureView gpuTextureView;
    private int allocatedWidth;
    private int allocatedHeight;
    private GpuFormat allocatedFormat;
    private int allocatedMipLevels;
    private boolean deleted;

    /** @return whether no pixel of a texture is translucent; false for one that is not known */
    public static boolean isWithoutTranslucency(int id)
    {
        return WITHOUT_TRANSLUCENCY.contains(id);
    }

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

        /* The pictures have four components: one of another kind can only be read as its bytes */
        ByteBuffer bytes = gpu.getFormat().blockSize() == 4 ? bytesFromGpuTexture(gpu) : null;

        return bytes == null ? null : new Pixels(bytes, gpu.getWidth(0), gpu.getHeight(0));
    }

    /** @return the pixels one after another in the format of the texture, to be freed by the caller; {@code null} for a texture that can't be read */
    public static ByteBuffer bytesFromGpuTexture(GpuTexture gpu)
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

        int byteSize = width * height * gpu.getFormat().blockSize();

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

                return out;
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

        device.createCommandEncoder().writeToTexture(this.gpuTexture, data, 0, 0, 0, 0, w, h);
    }

    public static Texture textureFromPixels(Pixels pixels, FilterMode filter)
    {
        Texture texture = new Texture();

        texture.setFilter(filter);
        texture.uploadTexture(pixels);
        texture.unbind();

        return texture;
    }

    /** With the number of OpenGL that the shared code has. */
    public static Texture textureFromPixels(Pixels pixels, int filter)
    {
        return textureFromPixels(pixels, filterOf(filter));
    }

    /** The filters that take the smaller copies of a texture are the same here: it says by itself whether it has them. */
    private static FilterMode filterOf(int number)
    {
        return number == 0x2600 || number == 0x2700 || number == 0x2702 ? FilterMode.NEAREST : FilterMode.LINEAR;
    }

    public Texture()
    {
        this.id = GpuTextureRegistry.allocateSyntheticId();
        GpuTextureRegistry.register(this.id, this);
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
        return RenderSystem.getSamplerCache().getSampler(this.wrap, this.wrap, this.filter, this.filter, this.isReallyMipmap());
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
    }

    public void bind(int unit)
    {
        ShaderDrawScope.setBoundTexture(unit, this);
    }

    public void unbind()
    {
        ShaderDrawScope.setBoundTexture(0, null);
    }

    public void unbind(int unit)
    {
        ShaderDrawScope.setBoundTexture(unit, null);
    }

    public void setFormat(TextureFormat format)
    {
        this.format = format;
    }

    public boolean isLinear()
    {
        return this.filter == FilterMode.LINEAR;
    }

    public void setFilterMipmap(boolean linear, boolean mipmap)
    {
        this.setFilter(linear ? FilterMode.LINEAR : FilterMode.NEAREST);

        if (!this.isMipmap() && mipmap)
        {
            this.generateMipmap();
        }

        this.setMaxMipLevel(mipmap ? 4 : 0);
    }

    public void setFilter(FilterMode filter)
    {
        this.filter = filter;
    }

    /** The ones of OpenGL that the shared code sets: how it is out of its borders, its filters and how many smaller copies it has. */
    public void setParameter(int parameter, int value)
    {
        if (parameter == 0x2802 || parameter == 0x2803)
        {
            this.setWrap(value == 0x2901 ? AddressMode.REPEAT : AddressMode.CLAMP_TO_EDGE);
        }
        else if (parameter == 0x2800 || parameter == 0x2801)
        {
            this.setFilter(value);
        }
        else if (parameter == 0x813D)
        {
            this.setMaxMipLevel(value);
        }
    }

    public void setFilter(int filter)
    {
        this.setFilter(filterOf(filter));
    }

    public void setWrap(AddressMode wrap)
    {
        this.wrap = wrap;
    }

    public void setMaxMipLevel(int level)
    {
        this.maxMipLevel = level;
    }

    public void delete()
    {
        this.deleted = true;

        if (this.id > 0)
        {
            WITHOUT_TRANSLUCENCY.remove(this.id);
            GpuTextureRegistry.unregister(this.id, this);
        }

        this.releaseGpuResources();
        this.id = -1;
    }

    public void setSize(int width, int height)
    {
        this.width = Math.max(1, width);
        this.height = Math.max(1, height);
        WITHOUT_TRANSLUCENCY.remove(this.id);

        this.ensureAllocated(this.width, this.height, 1);
    }

    public void updateTexture(Pixels pixels)
    {
        this.uploadTexture(0, pixels.width, pixels.height, pixels.getBuffer());
    }

    public void uploadTexture(Pixels pixels)
    {
        this.setFormat(pixels.bits == 4 ? TextureFormat.RGBA_U8 : TextureFormat.RGB_U8);
        this.uploadTexture(0, pixels.width, pixels.height, pixels.getBuffer());

        if (pixels.width * pixels.height <= MAX_LOOKED_AT && !pixels.hasTranslucency())
        {
            WITHOUT_TRANSLUCENCY.add(this.id);
        }

        pixels.delete();
    }

    public void uploadTexture(int level, int w, int h, ByteBuffer buffer)
    {
        int safeW = Math.max(1, w);
        int safeH = Math.max(1, h);

        if (level == 0)
        {
            this.width = safeW;
            this.height = safeH;
            WITHOUT_TRANSLUCENCY.remove(this.id);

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

        this.releaseGpuResources();

        this.gpuTexture = device.createTexture("bbs_texture", DEFAULT_USAGE, gpuFormat, safeW, safeH, 1, safeMips);
        this.gpuTextureView = device.createTextureView(this.gpuTexture);
        this.allocatedWidth = safeW;
        this.allocatedHeight = safeH;
        this.allocatedFormat = gpuFormat;
        this.allocatedMipLevels = safeMips;

        if (this.id <= 0)
        {
            this.id = GpuTextureRegistry.allocateSyntheticId();
        }

        GpuTextureRegistry.register(this.id, this);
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
