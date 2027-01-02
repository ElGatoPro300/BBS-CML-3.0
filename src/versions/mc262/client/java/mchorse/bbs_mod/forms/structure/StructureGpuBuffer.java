package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.FormLighting;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.modifiers.runtime.ModifierFrameClock;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.rendering.soft.SoftRange;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;

import java.lang.ref.Cleaner;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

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
    private static final Cleaner CLEANER = Cleaner.create();

    private final Sheets sheets = new Sheets();
    /** What tells where the vertices are on the picture of their holes, or {@code null} when they have none. */
    private final BakedFaces.Moved holed;
    private BakedStructure baked;

    /** The blocks in one light. */
    static final class Sheet
    {
        private final int light;
        private final long first;
        private long used;
        private boolean uploaded;
        /** The blocks that are not translucent, the ones that are, and all of them (the first ones, when there are no others). Those that have nothing are {@code null}. */
        private ImmediateDraw.Mesh solid;
        private ImmediateDraw.Mesh translucent;
        private ImmediateDraw.Mesh whole;

        private Sheet(int light, long frame)
        {
            this.light = light;
            this.first = frame;
            this.used = frame;
        }

        private void upload(BakedStructure baked, BakedFaces.Moved holed)
        {
            this.uploaded = true;
            this.solid = StructureGpuBuffer.upload(baked, holed, (layer) -> !layer.isTranslucent(), this.light);
            this.translucent = StructureGpuBuffer.upload(baked, holed, BakedLayer::isTranslucent, this.light);
        }

        private ImmediateDraw.Mesh whole(BakedStructure baked, BakedFaces.Moved holed)
        {
            if (this.whole == null)
            {
                this.whole = this.translucent == null ? this.solid : StructureGpuBuffer.upload(baked, holed, (layer) -> true, this.light);
            }

            return this.whole;
        }

        private void close()
        {
            for (ImmediateDraw.Mesh buffer : new ImmediateDraw.Mesh[] {this.solid, this.translucent, this.whole})
            {
                if (buffer != null)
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
            Minecraft.getInstance().execute(this::close);
        }
    }

    private static ImmediateDraw.Mesh upload(BakedStructure baked, BakedFaces.Moved holed, Predicate<BakedLayer> chosen, int contextLight)
    {
        if (baked.layers().stream().noneMatch(chosen))
        {
            return null;
        }

        RenderType target = BakedStructure.getEntityLayer(false);
        BufferBuilder builder = Tesselator.getInstance().begin(target.primitiveTopology(), target.format());

        for (int i = 0; i < baked.layers().size(); i++)
        {
            BakedLayer layer = baked.layers().get(i);

            if (chosen.test(layer))
            {
                write(builder, layer, holed == null ? null : holed.spotsOf(i), contextLight & 0xFFFF, contextLight >> 16 & 0xFFFF, baked.hasSkyOcclusion());
            }
        }

        MeshData built = builder.build();

        if (built == null)
        {
            return null;
        }

        return ImmediateDraw.upload(built);
    }

    /** @param spots where each vertex is on the picture of its holes, which goes in the place of the overlay, or {@code null} for none */
    private static void write(BufferBuilder builder, BakedLayer layer, int[] spots, int contextBlock, int contextSky, boolean skyOccluded)
    {
        ByteBuffer buf = layer.data();
        int count = layer.vertexCount();

        for (int i = 0; i < count; i++)
        {
            int base = i * BakedBuffer.STRIDE;
            int bakedLight = buf.getInt(base + 24);
            int lightU = Math.max(bakedLight & 0xFFFF, contextBlock);
            int lightV = skyOccluded ? Math.min(bakedLight >>> 16 & 0xFFFF, contextSky) : contextSky;

            builder.addVertex(buf.getFloat(base), buf.getFloat(base + 4), buf.getFloat(base + 8))
                .setColor(buf.get(base + 12) & 0xFF, buf.get(base + 13) & 0xFF, buf.get(base + 14) & 0xFF, buf.get(base + 15) & 0xFF)
                .setUv(buf.getFloat(base + 16), buf.getFloat(base + 20))
                .setOverlay(spots == null ? OverlayTexture.NO_OVERLAY : spots[i])
                .setUv2(lightU, lightV)
                .setNormal(buf.get(base + 28) / 127F, buf.get(base + 29) / 127F, buf.get(base + 30) / 127F);
        }
    }

    /** Whether what is drawn now goes as the game draws it: a shader pack has vertices of its own, and what moves the points, fills a framebuffer or takes an outline needs to see them. */
    public static boolean canBeUsed()
    {
        return FormUtilsClient.getProvider().getStream() == null && !BBSRendering.isIrisShadersEnabled() && Holes.isPlainDraw();
    }

    public StructureGpuBuffer()
    {
        this(null);
    }

    /** @param holed the faces of the structure as they are, with their holes apart ({@link BakedFaces.Holed}) */
    StructureGpuBuffer(BakedFaces.Moved holed)
    {
        this.holed = holed;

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
            sheet.upload(baked, this.holed);
        }

        return sheet.solid == null && sheet.translucent == null ? null : sheet;
    }

    /** Draws the structure as the game draws its blocks. */
    public boolean draw(BakedStructure baked, PoseStack stack, int contextLight, Color shade)
    {
        return this.draw(baked, stack, contextLight, shade, null);
    }

    /** @param holes what is left out of it, or {@code null} */
    boolean draw(BakedStructure baked, PoseStack stack, int contextLight, Color shade, Holes holes)
    {
        Sheet sheet = this.sheetOf(baked, contextLight);

        if (sheet == null)
        {
            return false;
        }

        SodiumSpriteHook.markActive(baked.sprites());

        /* The buffer keeps the normals of the structure, so the lights go into its space, as the normal matrix does with the normals of the CPU path */
        GpuBufferSlice lights = RenderSystem.getShaderLights();

        if (!FormLighting.get().turned(new Matrix3f(stack.last().normal()).transpose()))
        {
            return false;
        }

        try
        {
            this.draw(sheet.solid, BakedStructure.getEntityLayer(false), stack.last(), shade, holes);
            this.draw(sheet.translucent, BakedStructure.getEntityLayer(true), stack.last(), shade, holes);

            return true;
        }
        catch (Exception ex)
        {
            this.delete();

            return false;
        }
        finally
        {
            RenderSystem.setShaderLights(lights);
        }
    }

    private void draw(ImmediateDraw.Mesh mesh, RenderType layer, PoseStack.Pose entry, Color shade, Holes holes)
    {
        RenderPipeline pipeline = layer.pipeline();
        GpuProgram program = BBSRendering.getImmediateProgram(pipeline);

        this.draw(mesh, layer, pipeline, program, entry, shade, null, () ->
        {
            if (holes != null)
            {
                holes.begin(program, OverlayTexture.NO_OVERLAY);
            }

            GlStateManager._depthMask(pipeline.getDepthStencilState() != null && pipeline.getDepthStencilState().writeDepth());

            if (pipeline.getColorTargetState().blendFunction().isPresent())
            {
                GlStateManager._enableBlend();
                GlStateManager._blendFuncSeparate(770, 771, 1, 771);
            }
            else
            {
                GlStateManager._disableBlend();
            }
        });
    }

    /**
     * Draws all the blocks from the farthest to the nearest, or with {@code stamp} the solid ones alone and in any order, for their depth.
     *
     * @param range   what is drawn of it, when it is not its depth
     * @param prepare sets the state of the draw, for the program it is made with
     */
    void drawSoft(Sheet sheet, PoseStack.Pose entry, Color shade, boolean stamp, SoftRange range, Consumer<GpuProgram> prepare)
    {
        GpuProgram model = BBSPrograms.getModel();

        SodiumSpriteHook.markActive(this.baked.sprites());

        this.draw(
            stamp ? sheet.solid : sheet.whole(this.baked, this.holed), BakedStructure.getEntityLayer(false), BBSShaders.modelPipeline, model, entry, shade,
            stamp ? null : this.baked.backToFront(new Matrix4f(BBSRendering.getModelViewMatrix()).mul(entry.pose()), range),
            () ->
            {
                prepare.accept(model);
                /* The program of the mod turns the normals by itself */
                BBSShaders.uniformMatrix3(model, "NormalMat", new Matrix3f(entry.normal()));
            }
        );

        BBSShaders.uniformMatrix3(model, "NormalMat", new Matrix3f());
    }

    /** @param runs the order of the faces, or {@code null} to leave them in the one they have */
    private void draw(ImmediateDraw.Mesh mesh, RenderType layer, RenderPipeline pipeline, GpuProgram program, PoseStack.Pose entry, Color shade, int[] runs, Runnable prepare)
    {
        if (mesh == null || (runs != null && runs.length == 0) || program == null || program == Programs.of(GlProgram.INVALID_PROGRAM))
        {
            return;
        }

        try (RenderPassState state = new RenderPassState())
        {
            GlStateManager._enableDepthTest();
            DepthConvention.depthCloserOrEqual();

            if (layer.pipeline().isCull())
            {
                GlStateManager._enableCull();
            }
            else
            {
                GlStateManager._disableCull();
            }

            prepare.run();
            ShaderDrawScope.setColor(shade.r, shade.g, shade.b, shade.a);
            ImmediateDraw.draw(mesh, pipeline, program, new Matrix4f(BBSRendering.getModelViewMatrix()).mul(entry.pose()), layer, runs);
        }
        finally
        {
            ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
        }
    }

    public void delete()
    {
        this.sheets.close();
        this.baked = null;
    }
}
