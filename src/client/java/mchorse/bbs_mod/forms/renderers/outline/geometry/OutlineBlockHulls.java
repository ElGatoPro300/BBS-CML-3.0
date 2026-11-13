package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;

import org.lwjgl.opengl.GL11;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Outline (Geometry) of a block form. The block is drawn by the game, so the hull is made from what the game draws: the block is drawn once into a consumer that keeps its
 * triangles ({@link OutlineTriangleRecorder}), in the space of the block (the one of the form, before it is centered), and the hull of those triangles ({@link OutlineRecordedHull}) is
 * what is drawn, from the outermost layer to the innermost, after the block. A block state does not change, so the hull of a state is made once and kept (a limited number of them), and
 * the VAO of each width of it too. The hull is drawn as the one of a BOBJ mesh is: with the front faces culled, so what is seen is the far side and its rim peeks out past the block.
 *
 * <p>A block that the game draws with a block entity renderer (a chest, a bed, a banner) is recorded as it is drawn at rest through the same call, so its cuboids give a hull too; the
 * ones that move are the next phases. A block that draws nothing has no outline. Picking and the shadow map draw nothing. Render thread only.</p>
 */
public final class OutlineBlockHulls
{
    /** The block states kept and the widths kept for each. */
    private static final int MAX_STATES = 64;
    private static final int MAX_WIDTHS = 4;
    private static final float STEP = 64F;

    private static final Map<BlockState, Entry> ENTRIES = new LinkedHashMap<>(16, 0.75F, true);

    private OutlineBlockHulls()
    {}

    /** The hull of a state (or none, when the block draws nothing) and its VAO for each width. */
    private static final class Entry
    {
        private final OutlineRecordedHull hull;
        private final LinkedHashMap<Integer, ModelVAO> vaos = new LinkedHashMap<>(4, 0.75F, true);

        private Entry(OutlineRecordedHull hull)
        {
            this.hull = hull;
        }

        private ModelVAO vao(float width)
        {
            int key = Math.round(width * STEP);
            ModelVAO vao = this.vaos.get(key);

            if (vao == null)
            {
                int total = this.hull.vertexCount();

                vao = new ModelVAO(new ModelVAOData(this.hull.restPositions().clone(), this.hull.normals().clone(), new float[total * 4], this.hull.texCoords().clone()));
                vao.updateGeometry(this.hull.extrude(key / STEP / 16F), this.hull.inward());
                this.vaos.put(key, vao);
                this.trim(vao);
            }

            return vao;
        }

        private void trim(ModelVAO keep)
        {
            Iterator<ModelVAO> iterator = this.vaos.values().iterator();

            while (this.vaos.size() > MAX_WIDTHS && iterator.hasNext())
            {
                ModelVAO eldest = iterator.next();

                if (eldest == keep)
                {
                    break;
                }

                iterator.remove();
                eldest.delete();
            }
        }

        private void delete()
        {
            for (ModelVAO vao : this.vaos.values())
            {
                vao.delete();
            }

            this.vaos.clear();
        }
    }

    /**
     * Draws the outline of a block form, after the block.
     *
     * @param stack      the stack the block is drawn with (already moved to the corner of the block)
     * @param opacity    the opacity the form is drawn with
     * @param light      the light the block is drawn with
     * @param writeDepth whether the hull writes depth (a draw replayed from a queue leaves it to the queue)
     * @param picking    whether the draw is a picking pass: nothing is drawn
     */
    public static void draw(Form form, BlockState state, MatrixStack stack, float opacity, int light, boolean writeDepth, boolean picking)
    {
        List<OutlineGeometryLayer> layers = OutlineImmediateLayers.layersOf(form, picking);

        if (layers.isEmpty() || opacity <= 0F)
        {
            return;
        }

        Entry entry = entryOf(state);

        if (entry.hull == null)
        {
            return;
        }

        int cull = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);

        GL11.glCullFace(GL11.GL_FRONT);

        try
        {
            OutlineImmediateLayers.run(layers, opacity, writeDepth, null, (program, grow, color, layer) -> drawLayer(entry, program, grow, color, layer, stack, light));
        }
        finally
        {
            GL11.glCullFace(cull);
        }
    }

    private static void drawLayer(Entry entry, ShaderProgram program, float grow, float[] color, OutlineGeometryLayer layer, MatrixStack stack, int light)
    {
        boolean luminous = layer.style().luminous();
        ModelVAO vao = entry.vao(grow * 16F);

        /* A layer that is not luminous is lit like the block: the light it is drawn with and its normals; a luminous one ignores both. The walls come last: a layer that does not ask for them stops before them */
        OutlineGeometryPaint.lit(program, !luminous);
        ModelVAORenderer.renderRange(program, vao, stack, color[0], color[1], color[2], color[3], luminous ? LightmapTextureManager.MAX_LIGHT_COORDINATE : light, OutlineImmediateLayers.OVERLAY, 0, layer.style().walls() ? entry.hull.vertexCount() : entry.hull.firstWall());
        OutlineGeometryPaint.lit(program, false);
    }

    private static Entry entryOf(BlockState state)
    {
        Entry entry = ENTRIES.get(state);

        if (entry == null)
        {
            entry = new Entry(record(state));
            ENTRIES.put(state, entry);
            trim(entry);
        }

        return entry;
    }

    /** @return the hull of what the game draws for a block, or {@code null} when it draws nothing */
    private static OutlineRecordedHull record(BlockState state)
    {
        OutlineRecordedMesh mesh = new OutlineRecordedMesh();
        OutlineTriangleRecorder recorder = new OutlineTriangleRecorder(mesh, true);
        VertexConsumerProvider provider = (layer) -> recorder;

        try
        {
            MinecraftClient.getInstance().getBlockRenderManager().renderBlockAsEntity(state, new MatrixStack(), provider, LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV);
        }
        catch (RuntimeException e)
        {
            /* A block entity renderer that needs a world the block does not have: no outline for it */
            return null;
        }

        recorder.finish();

        return mesh.isEmpty() ? null : new OutlineRecordedHull(mesh);
    }

    private static void trim(Entry keep)
    {
        Iterator<Entry> iterator = ENTRIES.values().iterator();

        while (ENTRIES.size() > MAX_STATES && iterator.hasNext())
        {
            Entry eldest = iterator.next();

            if (eldest == keep)
            {
                break;
            }

            iterator.remove();
            eldest.delete();
        }
    }

    /** Frees every hull (a resource reload or the end of the session); they are made again when a form asks. */
    public static void release()
    {
        for (Entry entry : ENTRIES.values())
        {
            entry.delete();
        }

        ENTRIES.clear();
    }
}
