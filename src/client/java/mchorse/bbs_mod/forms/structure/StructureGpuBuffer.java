package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.modifiers.runtime.ModifierFrameClock;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferBuilder.BuiltBuffer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.system.MemoryUtil;

import java.lang.ref.Cleaner;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * The blocks of a {@link BakedStructure} in the memory of the graphics card, so a draw does not write its vertices again: the structure itself, and the copies of it that are
 * see-through, whose blocks are only put in order. Not for Iris nor for what changes the vertices (effects, filters, shapes).
 *
 * <p>The light is in the vertices, so there is a sheet for each light the structure is drawn in: a form and its copies stand in different ones in the same frame. One is made the second
 * frame its light is asked for, so what changes in every frame is drawn from the CPU and never uploaded.</p>
 */
public class StructureGpuBuffer
{
    private static final int FEWEST_SHEETS = 2;
    private static final int MOST_SHEETS = 8;
    /** How many vertices (36 bytes each) all the sheets can add up to, before there are fewer of them. */
    private static final int MOST_VERTICES = 2000000;
    /** Frames a light has to be out of use to be let go. */
    private static final long IDLE = 600L;
    private static final int[] QUAD = {0, 1, 2, 2, 3, 0};
    private static final Cleaner CLEANER = Cleaner.create();

    /** The indices of the draw in course. */
    private static int orderBuffer;

    private final Sheets sheets = new Sheets();
    private BakedStructure baked;

    /** The blocks in one light. */
    static final class Sheet
    {
        private final int light;
        private final long first;
        private long used;
        private boolean uploaded;
        /** The blocks that are not translucent, the ones that are, and all of them (the first ones, when there are no others). Those that have nothing are {@code null}. */
        private VertexBuffer solid;
        private VertexBuffer translucent;
        private VertexBuffer whole;

        private Sheet(int light, long frame)
        {
            this.light = light;
            this.first = frame;
            this.used = frame;
        }

        private void upload(BakedStructure baked)
        {
            this.uploaded = true;
            this.solid = StructureGpuBuffer.upload(baked, baked.layers().stream().filter((layer) -> !layer.isTranslucent()).toList(), this.light);
            this.translucent = StructureGpuBuffer.upload(baked, baked.layers().stream().filter(BakedStructure.BakedLayer::isTranslucent).toList(), this.light);
        }

        private VertexBuffer whole(BakedStructure baked)
        {
            if (this.whole == null)
            {
                this.whole = this.translucent == null ? this.solid : StructureGpuBuffer.upload(baked, baked.layers(), this.light);
            }

            return this.whole;
        }

        private void close()
        {
            for (VertexBuffer buffer : new VertexBuffer[] {this.solid, this.translucent, this.whole})
            {
                if (buffer != null && !buffer.isClosed())
                {
                    buffer.close();
                }
            }
        }
    }

    /** Apart from the buffer that has them, so they can be freed when it is gone. */
    private static final class Sheets
    {
        private final List<Sheet> sheets = new ArrayList<>();

        /** @return {@code null} when there are as many as there can be, and all of them are in use */
        private Sheet of(int light, long frame, int most)
        {
            Sheet found = null;
            Sheet oldest = null;

            for (Iterator<Sheet> it = this.sheets.iterator(); it.hasNext(); )
            {
                Sheet sheet = it.next();

                if (sheet.light == light)
                {
                    sheet.used = frame;
                    found = sheet;
                }
                else if (frame - sheet.used > IDLE)
                {
                    sheet.close();
                    it.remove();
                }
                else if (oldest == null || sheet.used < oldest.used)
                {
                    oldest = sheet;
                }
            }

            if (found != null)
            {
                return found;
            }

            if (oldest != null && this.sheets.size() >= most)
            {
                /* Taking the place of one that is asked for in every frame would upload both of them each time */
                if (oldest.used >= frame - 1L)
                {
                    return null;
                }

                oldest.close();
                this.sheets.remove(oldest);
            }

            Sheet made = new Sheet(light, frame);

            this.sheets.add(made);

            return made;
        }

        private void close()
        {
            this.sheets.forEach(Sheet::close);
            this.sheets.clear();
        }

        /** Of any thread. */
        private void release()
        {
            RenderSystem.recordRenderCall(this::close);
        }
    }

    private static VertexBuffer upload(BakedStructure baked, List<BakedStructure.BakedLayer> layers, int contextLight)
    {
        if (layers.isEmpty())
        {
            return null;
        }

        RenderLayer target = BakedStructure.getEntityLayer(false);
        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(target.getDrawMode(), target.getVertexFormat());

        for (BakedStructure.BakedLayer layer : layers)
        {
            write(builder, layer, contextLight & 0xFFFF, contextLight >> 16 & 0xFFFF, baked.hasSkyOcclusion());
        }

        BuiltBuffer built = builder.endNullable();

        if (built == null)
        {
            return null;
        }

        VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);

        buffer.bind();
        buffer.upload(built);
        VertexBuffer.unbind();

        return buffer;
    }

    private static void write(BufferBuilder builder, BakedStructure.BakedLayer layer, int contextBlock, int contextSky, boolean skyOccluded)
    {
        ByteBuffer buf = layer.data();
        int count = layer.vertexCount();

        for (int i = 0; i < count; i++)
        {
            int base = i * BakedBuffer.STRIDE;
            int bakedLight = buf.getInt(base + 24);
            int lightU = Math.max(bakedLight & 0xFFFF, contextBlock);
            int lightV = skyOccluded ? Math.min(bakedLight >>> 16 & 0xFFFF, contextSky) : contextSky;

            builder.vertex(buf.getFloat(base), buf.getFloat(base + 4), buf.getFloat(base + 8))
                .color(buf.get(base + 12) & 0xFF, buf.get(base + 13) & 0xFF, buf.get(base + 14) & 0xFF, buf.get(base + 15) & 0xFF)
                .texture(buf.getFloat(base + 16), buf.getFloat(base + 20))
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(lightU, lightV)
                .normal(buf.get(base + 28) / 127F, buf.get(base + 29) / 127F, buf.get(base + 30) / 127F)
                .next();
        }
    }

    /**
     * Draws a bound buffer with its faces in another order.
     *
     * @param runs the first vertex of each group of faces and how many it has, one group after another; together they are all of them
     */
    private static void drawInOrder(int[] runs, int vertices, Runnable draw)
    {
        /* The buffer draws with the type of the indices the game shares between all the quads */
        boolean shorts = RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS).getIndexType() == VertexFormat.IndexType.SHORT;
        ByteBuffer indices = MemoryUtil.memAlloc(vertices / 4 * QUAD.length * (shorts ? Short.BYTES : Integer.BYTES));
        int shared = GL11.glGetInteger(GL15.GL_ELEMENT_ARRAY_BUFFER_BINDING);

        try
        {
            for (int run = 0; run < runs.length; run += 2)
            {
                for (int quad = runs[run]; quad < runs[run] + runs[run + 1]; quad += 4)
                {
                    for (int corner : QUAD)
                    {
                        if (shorts)
                        {
                            indices.putShort((short) (quad + corner));
                        }
                        else
                        {
                            indices.putInt(quad + corner);
                        }
                    }
                }
            }

            indices.flip();

            if (orderBuffer == 0)
            {
                orderBuffer = GL15.glGenBuffers();
            }

            GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, orderBuffer);
            GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, indices, GL15.GL_STREAM_DRAW);
            draw.run();
        }
        finally
        {
            /* The indices are a part of what the buffer remembers, and it is drawn without an order too */
            GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, shared);
            MemoryUtil.memFree(indices);
        }
    }

    /** Whether what is drawn now goes as the game draws it: a shader pack has vertices of its own, and what moves the points, fills a framebuffer or takes an outline needs to see them. */
    public static boolean canBeUsed()
    {
        return FormUtilsClient.getProvider().getStream() == null && !BBSRendering.isIrisShadersEnabled() && !FramebufferEmission.filling() && !ModelOutlineRenderer.get().isActive();
    }

    /** The program of the mod turns the normals by itself. */
    private static void turnNormals(Matrix3f matrix)
    {
        ShaderProgram program = RenderSystem.getShader();
        GlUniform normals = program == null ? null : program.getUniform("NormalMat");

        if (normals != null)
        {
            normals.set(matrix);
        }
    }

    public StructureGpuBuffer()
    {
        /* A form that is not used any more tells nobody */
        CLEANER.register(this, this.sheets::release);
    }

    /** @return the blocks in a light, or {@code null} when they have to be drawn from the CPU */
    Sheet sheetOf(BakedStructure baked, int contextLight)
    {
        if (baked == null || !baked.isMadeOfQuads())
        {
            return null;
        }

        if (this.baked != baked)
        {
            this.delete();
            this.baked = baked;
        }

        long frame = ModifierFrameClock.frame();
        int most = Math.max(FEWEST_SHEETS, Math.min(MOST_SHEETS, MOST_VERTICES / Math.max(1, baked.vertexCount())));
        Sheet sheet = this.sheets.of(contextLight, frame, most);

        if (sheet == null || sheet.first == frame)
        {
            return null;
        }

        if (!sheet.uploaded)
        {
            sheet.upload(baked);
        }

        return sheet.solid == null && sheet.translucent == null ? null : sheet;
    }

    /** Draws the structure as the game draws its blocks. */
    public boolean draw(BakedStructure baked, MatrixStack stack, int contextLight, Color shade)
    {
        Sheet sheet = this.sheetOf(baked, contextLight);

        if (sheet == null)
        {
            return false;
        }

        SodiumSpriteHook.markActive(baked.sprites());

        /* The buffer keeps the normals of the structure, so the lights go into its space, as the normal matrix does with the normals of the CPU path */
        Vector3f[] lights = RenderSystem.shaderLightDirections;
        Vector3f light0 = new Vector3f(lights[0]);
        Vector3f light1 = new Vector3f(lights[1]);
        Matrix3f toStructure = new Matrix3f(stack.peek().getNormalMatrix()).transpose();

        RenderSystem.setShaderLights(toStructure.transform(new Vector3f(light0)), toStructure.transform(new Vector3f(light1)));

        try
        {
            this.draw(sheet.solid, BakedStructure.getEntityLayer(false), stack.peek(), shade, null, () -> {});
            this.draw(sheet.translucent, BakedStructure.getEntityLayer(true), stack.peek(), shade, null, () -> {});

            return true;
        }
        catch (Exception ex)
        {
            this.delete();

            return false;
        }
        finally
        {
            RenderSystem.setShaderLights(light0, light1);
        }
    }

    /**
     * Draws all the blocks from the farthest to the nearest, or with {@code stamp} the solid ones alone and in any order, for their depth.
     *
     * @param prepare sets the program of the mod and the state, once the layer has set its own
     */
    void drawSoft(Sheet sheet, MatrixStack.Entry entry, Color shade, boolean stamp, Runnable prepare)
    {
        SodiumSpriteHook.markActive(this.baked.sprites());

        this.draw(
            stamp ? sheet.solid : sheet.whole(this.baked), BakedStructure.getEntityLayer(false), entry, shade,
            stamp ? null : this.baked.backToFront(new Matrix4f(RenderSystem.getModelViewMatrix()).mul(entry.getPositionMatrix())),
            () ->
            {
                prepare.run();
                turnNormals(new Matrix3f(entry.getNormalMatrix()));
            }
        );
        turnNormals(new Matrix3f());
    }

    /** @param runs the order of the faces, or {@code null} to leave them in the one they have */
    private void draw(VertexBuffer buffer, RenderLayer layer, MatrixStack.Entry entry, Color shade, int[] runs, Runnable prepare)
    {
        if (buffer == null)
        {
            return;
        }

        layer.startDrawing();
        prepare.run();

        ShaderProgram shader = RenderSystem.getShader();

        if (shader != null)
        {
            GlUniform chunkOffset = shader.getUniform("ChunkOffset");

            if (chunkOffset != null)
            {
                chunkOffset.set(0F, 0F, 0F);
            }

            RenderSystem.setShaderColor(shade.r, shade.g, shade.b, shade.a);
            buffer.bind();

            Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(entry.getPositionMatrix());

            if (runs == null)
            {
                buffer.draw(modelView, RenderSystem.getProjectionMatrix(), shader);
            }
            else
            {
                drawInOrder(runs, this.baked.vertexCount(), () -> buffer.draw(modelView, RenderSystem.getProjectionMatrix(), shader));
            }

            VertexBuffer.unbind();
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        }

        layer.endDrawing();
    }

    public void delete()
    {
        this.sheets.close();
        this.baked = null;
    }
}
