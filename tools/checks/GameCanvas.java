import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.RenderPearlDraw;
import mchorse.bbs_mod.graphics.RenderTypeDrawScissor;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.resources.Identifier;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.targets.RenderFramebuffer;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.Optional;

/**
 * Where a client check draws and how it reads what was drawn, with the commands of the game (26.4 only runs on Vulkan).
 * The game takes none of them while a render pass is open: call it from {@code LevelRenderEvents.END_MAIN} or from a screen.
 */
final class GameCanvas implements AutoCloseable
{
    private static final RenderPipeline COPY = RenderPipeline.builder()
        .withLocation(Identifier.fromNamespaceAndPath("bbs", "pipeline/check_copy"))
        .withVertexShader(Identifier.fromNamespaceAndPath("bbs", "core/outline_screen"))
        .withFragmentShader(Identifier.fromNamespaceAndPath("minecraft", "core/blit_screen"))
        .withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
        .withColorTargetState(ColorTargetState.DEFAULT)
        .withDepthStencilState(Optional.empty())
        .withCull(false)
        .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
        .build();

    private final int size;
    private final RenderTarget target;
    private final boolean pack;

    /** The targets a shader pack draws on instead of the one of the game. Apart, so a check without Iris does not load its classes. */
    private static final class PackTargets
    {
        private static RenderFramebuffer current()
        {
            IrisRenderingPipeline pipeline = (IrisRenderingPipeline) Iris.getPipelineManager().getPipelineNullable();

            return pipeline.getWorldTargets().getFramebuffer(pipeline.getWorldTargetPhase());
        }

        private static GpuTextureView color()
        {
            return current().getColorViews().get(0);
        }

        private static GpuTextureView depth()
        {
            return current().getDepthView();
        }
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static CommandEncoder encoder()
    {
        return RenderSystem.getDevice().createCommandEncoder();
    }

    static void clear(GpuTexture color, float r, float g, float b, float a)
    {
        encoder().clearColorTexture(color, new Vector4f(r, g, b, a));
    }

    static void clearDepth(GpuTexture depth, double value)
    {
        encoder().clearDepthTexture(depth, value);
    }

    /** Leaves a target transparent, with nothing in front of the farthest depth. */
    static void clear(RenderTarget target)
    {
        clear(target.getColorTexture(), 0F, 0F, 0F, 0F);

        if (target.getDepthTexture() != null)
        {
            clearDepth(target.getDepthTexture(), DepthConvention.FARTHEST);
        }
    }

    /** Gives some columns of a depth texture a depth of their own. */
    static void fillDepth(GpuTexture depth, double value, int x, int width)
    {
        int height = depth.getHeight(0);
        Texture fill = OffscreenTextures.create(width, height, TextureFormat.DEPTH_F24, FilterMode.NEAREST);

        try
        {
            clearDepth(fill.getGpuTexture(), value);
            encoder().copyTextureToTexture(fill.getGpuTexture(), depth, 0, x, 0, 0, 0, width, height);
        }
        finally
        {
            fill.delete();
        }
    }

    private static ByteBuffer bytes(GpuTexture texture)
    {
        require(texture.getFormat().blockSize() == 4, "Not a texture of four bytes per pixel: " + texture.getFormat());

        Pixels pixels = Texture.pixelsFromGpuTexture(texture);

        require(pixels != null, "The texture cannot be read: " + texture.getLabel());

        try
        {
            ByteBuffer copy = BufferUtils.createByteBuffer(pixels.width * pixels.height * 4);

            copy.put(pixels.getBuffer().slice()).flip();

            return copy;
        }
        finally
        {
            pixels.delete();
        }
    }

    /** The red, green, blue and alpha of every pixel. */
    static ByteBuffer color(GpuTexture texture)
    {
        require(texture.getFormat() == GpuFormat.RGBA8_UNORM, "Not a texture of eight bits per channel: " + texture.getFormat());

        return bytes(texture);
    }

    static ByteBuffer color(RenderTarget target)
    {
        return color(target.getColorTexture());
    }

    static float[] depth(GpuTexture texture)
    {
        require(texture.getFormat() == GpuFormat.D32_FLOAT, "Not a depth texture of 32 bits: " + texture.getFormat());

        ByteBuffer bytes = bytes(texture);
        float[] depth = new float[bytes.remaining() / 4];

        bytes.asFloatBuffer().get(depth);

        return depth;
    }

    /** What a shader reads in a texture of any format, from one corner to the other, in eight bits per channel. */
    static ByteBuffer sample(GpuTextureView source, GpuSampler sampler, int width, int height, float u0, float v0, float u1, float v1)
    {
        Texture copy = OffscreenTextures.create(width, height, TextureFormat.RGBA_U8, FilterMode.NEAREST);
        Framebuffer target = new Framebuffer().deleteTextures().attach(copy);

        try (RenderPassState state = new RenderPassState(); GlState.WriteScope writes = GlState.overrideWrites(null, null))
        {
            BBSRendering.renderOffscreen(() ->
            {
                BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX);

                builder.addVertex(-1F, -1F, 0F).setUv(u0, v0);
                builder.addVertex(1F, -1F, 0F).setUv(u1, v0);
                builder.addVertex(1F, 1F, 0F).setUv(u1, v1);
                builder.addVertex(-1F, 1F, 0F).setUv(u0, v1);

                target.apply();
                GlState._disableScissorTest();
                RenderTypeDrawScissor.disable();
                RenderPearlDraw.draw(builder.buildOrThrow(), COPY, List.of(new PreparedRenderType.Texture("InSampler", source, sampler)), new Matrix4f(), new Matrix4f());
            });

            return color(copy.getGpuTexture());
        }
        finally
        {
            target.delete();
        }
    }

    static ByteBuffer sample(GpuTextureView source)
    {
        GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);

        return sample(source, nearest, source.getWidth(0), source.getHeight(0), 0F, 0F, 1F, 1F);
    }

    /** @param pack draw with the programs of the shader pack: it only takes the draws on the target of the game, and sends them to its own */
    GameCanvas(String name, int size, boolean pack)
    {
        this.size = size;
        this.pack = pack;
        this.target = pack ? Minecraft.getInstance().gameRenderer.mainRenderTarget() : new TextureTarget(name, size, size, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);

        require(this.target.width >= size && this.target.height >= size, "The window is too small for the check");
    }

    /** The texture the draws end up in. */
    private GpuTextureView output()
    {
        return this.pack ? PackTargets.color() : this.target.getColorTextureView();
    }

    GpuTextureView depthOutput()
    {
        return this.pack ? PackTargets.depth() : this.target.getDepthTextureView();
    }

    /** Sends the draws that follow to the first pixels of the canvas, with nothing left out by an earlier state. */
    void bind()
    {
        Framebuffer.bindMinecraft(this.target);
        GlState._viewport(0, 0, this.size, this.size);
        GlState._disableScissorTest();
        RenderTypeDrawScissor.disable();
    }

    void clear()
    {
        clear(this.output().texture(), 0F, 0F, 0F, 0F);
        clearDepth(this.depthOutput().texture(), DepthConvention.FARTHEST);
    }

    /** The pixels of the canvas, {@code size} by {@code size}. */
    ByteBuffer read()
    {
        if (!this.pack)
        {
            return color(this.target);
        }

        GpuTextureView output = this.output();
        ByteBuffer all = sample(output);
        ByteBuffer pixels = BufferUtils.createByteBuffer(this.size * this.size * 4);

        for (int y = 0; y < this.size; y++)
        {
            pixels.put(all.slice(y * output.getWidth(0) * 4, this.size * 4));
        }

        return pixels.flip();
    }

    @Override
    public void close()
    {
        if (!this.pack)
        {
            this.target.destroyBuffers();
        }
    }
}
