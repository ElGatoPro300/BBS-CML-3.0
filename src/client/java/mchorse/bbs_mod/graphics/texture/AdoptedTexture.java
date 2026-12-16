package mchorse.bbs_mod.graphics.texture;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.mixin.client.GpuDeviceAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.opengl.GlDevice;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import com.mojang.renderpearl.backend.opengl.GlTextureView;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Bridges a BBS raw-GL Texture into the vanilla two-phase GUI so
 * GuiGraphicsExtractor.drawTexture can sample it. Zero-copy: adopts the GL id.
 */
public final class AdoptedTexture
{
    private static final int USAGE = GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT;

    private static final Map<Texture, Cached> REGISTRY = new WeakHashMap<>();
    private static final Map<Integer, Cached> GLID_REGISTRY = new HashMap<>();
    private static int counter;

    private AdoptedTexture()
    {}

    private static final class Cached
    {
        private final Identifier id;
        private final int width;
        private final int height;
        private final boolean linear;
        private final boolean mipmap;

        private Cached(Identifier id, int width, int height, boolean linear, boolean mipmap)
        {
            this.id = id;
            this.width = width;
            this.height = height;
            this.linear = linear;
            this.mipmap = mipmap;
        }
    }

    public static GpuTextureView view(Texture texture)
    {
        if (texture == null || !texture.isValid())
        {
            return null;
        }

        Identifier id = identifier(texture);
        TextureHandle handle = Minecraft.getInstance().getTextureManager().getTexture(id);

        return handle != null ? handle.textureView() : null;
    }

    public static Identifier identifier(Texture texture)
    {
        if (texture == null || !texture.isValid())
        {
            return null;
        }

        int width = Math.max(1, texture.width);
        int height = Math.max(1, texture.height);
        boolean linear = texture.isLinear();
        boolean mipmap = texture.isReallyMipmap();
        Cached cached = REGISTRY.get(texture);

        if (cached != null && cached.width == width && cached.height == height && cached.linear == linear && cached.mipmap == mipmap)
        {
            return cached.id;
        }

        Identifier id = cached != null ? cached.id : Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "adopted/" + (counter++));

        register(id, texture.id, "bbs_adopted_" + texture.id, width, height, linear, mipmap);
        REGISTRY.put(texture, new Cached(id, width, height, linear, mipmap));

        return id;
    }

    public static Identifier identifier(int glId, int width, int height, boolean linear)
    {
        return identifier(glId, width, height, linear, false);
    }

    public static Identifier identifier(int glId, int width, int height, boolean linear, boolean mipmap)
    {
        if (glId < 0)
        {
            return null;
        }

        int safeW = Math.max(1, width);
        int safeH = Math.max(1, height);
        Cached cached = GLID_REGISTRY.get(glId);

        if (cached != null && cached.width == safeW && cached.height == safeH && cached.linear == linear && cached.mipmap == mipmap)
        {
            return cached.id;
        }

        Identifier id = cached != null ? cached.id : Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "adopted/glid_" + glId + (linear ? "_lin" : "_nea") + (mipmap ? "_mip" : ""));

        register(id, glId, "bbs_adopted_glid_" + glId, safeW, safeH, linear, mipmap);
        GLID_REGISTRY.put(glId, new Cached(id, safeW, safeH, linear, mipmap));

        return id;
    }

  /** Non-owning handle for Iris and other callers that need a {@link TextureHandle} view of a GL id. */
    public static TextureHandle borrow(int glId, int width, int height)
    {
        return createResources(glId, "bbs_borrowed_" + glId, width, height, false, false);
    }

    private static void register(Identifier id, int glId, String label, int width, int height, boolean linear, boolean mipmap)
    {
        TextureResources resources = createResources(glId, label, width, height, linear, mipmap);

        Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(resources));
    }

    private static GlDevice glDevice()
    {
        return (GlDevice) ((GpuDeviceAccessor) RenderSystem.getDevice()).bbs$getBackend();
    }

    private static TextureResources createResources(int glId, String label, int width, int height, boolean linear, boolean mipmap)
    {
        AdoptedGlTexture glTexture = new AdoptedGlTexture(glId, label, width, height);
        GpuTextureView textureView = new AdoptedGlTextureView(glTexture);
        FilterMode filter = linear ? FilterMode.LINEAR : FilterMode.NEAREST;
        GpuSampler sampler = RenderSystem.getSamplerCache().getSampler(
            AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, filter, filter, mipmap);

        return new TextureResources(glTexture, textureView, sampler);
    }

    private static final class AdoptedGlTexture extends GlTexture
    {
        private AdoptedGlTexture(int glId, String label, int width, int height)
        {
            super(glDevice(), USAGE, label, GpuFormat.RGBA8_UNORM,
                Math.max(1, width), Math.max(1, height), 1, 1, glId, glDevice().frameBufferCache());
        }

        @Override
        public void close()
        {
        }
    }

    private static final class AdoptedGlTextureView extends GlTextureView
    {
        private AdoptedGlTextureView(AdoptedGlTexture texture)
        {
            super(glDevice(), texture, 0, 1, glDevice().frameBufferCache());
        }

        @Override
        public void close()
        {
        }
    }
}
