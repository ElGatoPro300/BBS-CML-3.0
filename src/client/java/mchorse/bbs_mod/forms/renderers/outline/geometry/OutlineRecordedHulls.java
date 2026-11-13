package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import org.lwjgl.opengl.GL11;

import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/**
 * The Outline (Geometry) of the forms that the game draws through a vertex consumer and that do not move (a block, an item). What the game draws is recorded once into a
 * {@link OutlineRecordedMesh} by the form that owns it (see {@link OutlineBlockHulls} and {@link OutlineItemHulls}), in the space of the form, and kept by the key the form gives (a
 * block state, a model of an item and how it is held): a limited number of them are, and the VAO of each width of each. The hull of the triangles ({@link OutlineRecordedHull}) is drawn, from the
 * outermost layer to the innermost, after the form, as the one of a BOBJ mesh is: with the front faces culled, so what is seen is the far side and its rim peeks out past the form. A mesh
 * that is a flat sprite (a generated item, when the form asks for it) is outlined by the flat pass instead, from the silhouette of the sprite ({@link OutlineFlatQuad}). Picking and the
 * shadow map draw nothing. Render thread only.
 */
public final class OutlineRecordedHulls
{
    /** The block states kept and the widths kept for each. */
    private static final int MAX_STATES = 128;
    private static final int MAX_WIDTHS = 4;
    private static final float STEP = 64F;

    private static final Map<Object, Handle> ENTRIES = new LinkedHashMap<>(16, 0.75F, true);
    /** The hulls that the forms keep themselves (see {@link #own}), so a resource reload frees their VAOs too. */
    private static final Set<Handle> OWNED = Collections.newSetFromMap(new WeakHashMap<>());

    private OutlineRecordedHulls()
    {}

    /** The hull of a state (or none, when the block draws nothing) and its VAO for each width. */
    public static final class Handle
    {
        /** The hull, or {@code null} for a flat sprite or for a form that draws nothing. */
        private final OutlineRecordedHull hull;
        private final OutlineFlatQuad flat;
        private final LinkedHashMap<Integer, ModelVAO> vaos = new LinkedHashMap<>(4, 0.75F, true);

        private Handle(OutlineRecordedHull hull, OutlineFlatQuad flat)
        {
            this.hull = hull;
            this.flat = flat;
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

        /** Frees the VAOs; they are made again if the hull is drawn again. */
        public void delete()
        {
            for (ModelVAO vao : this.vaos.values())
            {
                vao.delete();
            }

            this.vaos.clear();
        }
    }

    /**
     * Draws the outline of a form, after it.
     *
     * @param key        what the mesh is kept by (it needs {@code equals} and {@code hashCode}): the same key must be the same mesh
     * @param source     records what the form draws (called once for a key), in the space of the stack
     * @param atlas      the GL id of the texture a flat sprite is cut from, or 0 when the form has no flat sprites; the mesh is a sprite when it is one and this is given
     * @param stack      the stack the form is drawn with
     * @param opacity    the opacity the form is drawn with
     * @param light      the light the form is drawn with
     * @param writeDepth whether the hull writes depth (a draw replayed from a queue leaves it to the queue)
     * @param picking    whether the draw is a picking pass: nothing is drawn
     */
    public static void draw(Form form, Object key, Supplier<OutlineRecordedMesh> source, int atlas, MatrixStack stack, float opacity, int light, boolean writeDepth, boolean picking)
    {
        List<OutlineGeometryLayer> layers = OutlineImmediateLayers.layersOf(form, picking);

        if (layers.isEmpty() || opacity <= 0F)
        {
            return;
        }

        drawHandle(entryOf(key, source, atlas > 0), layers, atlas, stack, opacity, light, writeDepth);
    }

    /**
     * A hull that the form keeps itself, for a mesh too big to share the cache with the others (a structure): the form frees it with {@link Handle#delete} when it is not needed.
     *
     * @return the hull of the mesh, which is not a flat sprite
     */
    public static Handle own(OutlineRecordedMesh mesh)
    {
        Handle handle = new Handle(new OutlineRecordedHull(mesh), null);

        OWNED.add(handle);

        return handle;
    }

    /** Draws the outline of a form from a hull that it keeps (see {@link #own}), after the form; the arguments are those of the other {@code draw}. */
    public static void draw(Form form, Handle handle, MatrixStack stack, float opacity, int light, boolean writeDepth, boolean picking)
    {
        List<OutlineGeometryLayer> layers = OutlineImmediateLayers.layersOf(form, picking);

        if (layers.isEmpty() || opacity <= 0F)
        {
            return;
        }

        drawHandle(handle, layers, 0, stack, opacity, light, writeDepth);
    }

    private static void drawHandle(Handle entry, List<OutlineGeometryLayer> layers, int atlas, MatrixStack stack, float opacity, int light, boolean writeDepth)
    {
        if (entry.flat != null)
        {
            drawFlat(entry.flat, atlas, layers, stack, opacity, light);

            return;
        }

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

    /** A sprite: the flat pass draws its shell, cut to the silhouette of the texels, in the plane of the sprite. */
    private static void drawFlat(OutlineFlatQuad flat, int atlas, List<OutlineGeometryLayer> layers, MatrixStack stack, float opacity, int light)
    {
        OutlineFlatImage image = OutlineFlatImage.of(atlas);

        if (image == null)
        {
            return;
        }

        Matrix4f plane = new Matrix4f().set(flat.plane());
        MatrixStack drawStack = new MatrixStack();

        drawStack.peek().getPositionMatrix().set(stack.peek().getPositionMatrix()).mul(plane);
        drawStack.peek().getNormalMatrix().set(stack.peek().getNormalMatrix()).mul(new Matrix3f(plane));
        OutlineFlatPass.drawLayers(layers, drawStack, flat.quadXY(), flat.uvXY(), image, true, light, opacity, false, null, null, ColorPassPlan.EMPTY, true);
    }

    private static void drawLayer(Handle entry, ShaderProgram program, float grow, float[] color, OutlineGeometryLayer layer, MatrixStack stack, int light)
    {
        boolean luminous = layer.style().luminous();
        ModelVAO vao = entry.vao(grow * 16F);

        /* A layer that is not luminous is lit like the form: the light it is drawn with and its normals; a luminous one ignores both. The walls come last: a layer that does not ask for them stops before them */
        OutlineGeometryPaint.lit(program, !luminous);
        ModelVAORenderer.renderRange(program, vao, stack, color[0], color[1], color[2], color[3], luminous ? LightmapTextureManager.MAX_LIGHT_COORDINATE : light, OutlineImmediateLayers.OVERLAY, 0, layer.style().walls() ? entry.hull.vertexCount() : entry.hull.firstWall());
        OutlineGeometryPaint.lit(program, false);
    }

    private static Handle entryOf(Object key, Supplier<OutlineRecordedMesh> source, boolean flat)
    {
        Handle entry = ENTRIES.get(key);

        if (entry == null)
        {
            OutlineRecordedMesh mesh = source.get();
            boolean empty = mesh == null || mesh.isEmpty();
            OutlineFlatQuad sprite = empty || !flat ? null : OutlineFlatQuad.of(mesh);

            entry = new Handle(empty || sprite != null ? null : new OutlineRecordedHull(mesh), sprite);
            ENTRIES.put(key, entry);
            trim(entry);
        }

        return entry;
    }

    private static void trim(Handle keep)
    {
        Iterator<Handle> iterator = ENTRIES.values().iterator();

        while (ENTRIES.size() > MAX_STATES && iterator.hasNext())
        {
            Handle eldest = iterator.next();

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
        for (Handle entry : ENTRIES.values())
        {
            entry.delete();
        }

        ENTRIES.clear();

        for (Handle handle : OWNED)
        {
            handle.delete();
        }
    }
}
