package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.client.render.EntityPreviewRenderHelper;
import mchorse.bbs_mod.client.rendering.holes.HoleTarget;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.renderers.FormGeometry;
import mchorse.bbs_mod.modifiers.geometry.CutQuads;
import mchorse.bbs_mod.modifiers.geometry.DeformingVertexConsumer;
import mchorse.bbs_mod.modifiers.geometry.GeometryChain;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.geometry.QuadRoute;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryQuads;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySurface;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;
import mchorse.bbs_mod.utils.MatrixStackUtils;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * What the geometry modifiers do to a mob in one draw. When it is the same matrix for all of the mob it is already in the stack it is drawn with, so
 * everything its renderer draws takes it; if not, each cube takes the one of its bone ({@code ModelPartMixin}). What the matrix cannot do is done to the
 * vertices, as they are written. It goes with the draws that wait in a queue. Render thread only.
 */
public final class MobShape
{
    /** The matrix that is in the stack, or {@code null}. */
    private final Matrix4f whole;
    /** The matrix of each bone, in the space of the root of the form; only when there is no whole one. */
    private final Map<String, Matrix4f> bones;
    /** The bones, and what goes with none of them, whose points are moved or left out. */
    private final Map<String, Points> points;
    /** The parts as they were drawn last: the same mob is drawn again for a glint or an effect. */
    private final Map<ModelPart, Placed> parts = new IdentityHashMap<>();

    /**
     * What is done to the points of a bone.
     *
     * @param faces      what the faces are of
     */
    private record Points(GeometryChain chain, GeometryPiece.Part faces, GeometryQuads quads)
    {
        /** @param toDraw from the space of the root of the form to the one of the draw, with the matrix of the bone */
        private GeometryStream stream(GeometryPiece.Part faces, Matrix4f toDraw)
        {
            BoneDeform deform = BoneDeform.of(this.chain, new Matrix4f(), faces);

            return deform == null ? null : GeometryStream.of(this.quads, deform, toDraw);
        }
    }

    private record Placed(Matrix4f matrix, GeometryStream stream)
    {}

    /** The draw in course: its shape, and the way to the root of the form and back. */
    private static final class Scope implements QuadRoute
    {
        private final MobShape shape;
        private final Matrix4f root;
        private final Matrix4f back;
        private final Map<String, GeometryStream> streams = new HashMap<>();
        private final List<DeformingVertexConsumer> writing = new ArrayList<>();
        /** Whether the vertices of the mob come here, and what is drawn now: a part, or an item and all that it draws. */
        private boolean moving;
        /** Whether some of its points lose something. */
        private final boolean holed;
        private boolean noted;
        private boolean part;
        private boolean item;
        private GeometryStream now;
        /** Where the mob is drawn, with its points moved. */
        private VertexConsumerProvider provider;

        private Scope(MobShape shape, Matrix4f root)
        {
            this.shape = shape;
            this.root = new Matrix4f(root);
            this.back = new Matrix4f(root).invert();
            this.holed = shape.points.values().stream().anyMatch((points) -> points.chain().choosesBlocks());
        }

        @Override
        public GeometryStream stream()
        {
            return this.now;
        }

        /** The faces of the parts of a translucent mob are sorted once they are where they are seen. */
        @Override
        public VertexConsumer target(VertexConsumer buffer)
        {
            return this.part ? MobQuadSorter.intercept(buffer) : buffer;
        }

        private VertexConsumer buffer(VertexConsumerProvider provider, RenderLayer layer)
        {
            this.flush();

            HoleTarget.take();

            VertexConsumer buffer = provider instanceof CustomVertexConsumerProvider consumers ? consumers.getBuffer(layer, this.holed) : provider.getBuffer(layer);
            HoleTarget target = HoleTarget.take();

            if (layer.getDrawMode() != VertexFormat.DrawMode.QUADS)
            {
                return buffer;
            }

            DeformingVertexConsumer consumer = new DeformingVertexConsumer(buffer, this, this.noted ? CutQuads.of(CustomVertexConsumerProvider.lastLayer()) : null, target);

            this.writing.add(consumer);

            return consumer;
        }

        private void flush()
        {
            this.writing.forEach(DeformingVertexConsumer::flush);
        }

        /** Runs a part of the draw with something else done to its points. */
        private void with(GeometryStream stream, boolean part, boolean item, Runnable draw)
        {
            this.flush();

            GeometryStream previous = this.now;
            boolean previousPart = this.part;
            boolean previousItem = this.item;

            this.now = stream;
            this.part = part;
            this.item = item;

            try
            {
                draw.run();
                this.flush();
            }
            finally
            {
                this.now = previous;
                this.part = previousPart;
                this.item = previousItem;
            }
        }

        private Matrix4f toDraw(String bone)
        {
            Matrix4f matrix = this.shape.bones.get(bone);

            return matrix == null ? this.root : new Matrix4f(this.root).mul(matrix);
        }

        /** What is done to the points of a bone, whatever is drawn with it. */
        private GeometryStream of(String bone)
        {
            Points points = this.shape.points.get(bone);

            return points == null ? null : this.streams.computeIfAbsent(bone, (key) -> points.stream(points.faces(), this.toDraw(bone)));
        }

        private GeometryStream of(ModelPart part, Matrix4f matrix)
        {
            GeometryStream bone = this.of(MobPoseRenderContext.limbOf(part));

            if (bone == null)
            {
                return null;
            }

            Placed placed = this.shape.parts.get(part);

            if (placed == null || !placed.matrix().equals(matrix))
            {
                placed = new Placed(new Matrix4f(matrix), bone.at(matrix));
                this.shape.parts.put(part, placed);
            }

            return placed.stream();
        }
    }

    private static Scope current;

    /**
     * @param quads      what was needed to cut the faces of each bone in other draws, which is added to
     * @return what is done to a mob, or {@code null} for nothing
     */
    public static MobShape of(FormGeometry geometry, MobGeometrySource source, Map<String, GeometryQuads> quads)
    {
        Matrix4f whole = geometry.whole();
        Map<String, Matrix4f> bones = new HashMap<>();
        Map<String, Points> points = new HashMap<>();

        for (String bone : source.places())
        {
            GeometryChain chain = geometry.chain(bone);
            Matrix4f matrix = whole == null ? geometry.placed(bone) : null;

            if (matrix != null)
            {
                bones.put(bone, matrix);
            }

            if (chain != null && chain.needsMesh())
            {
                points.put(bone, new Points(chain, source.faces(bone), quads.computeIfAbsent(bone, GeometryQuads::new)));
            }
        }

        MobShape shape = whole == null && bones.isEmpty() && points.isEmpty() ? null : new MobShape(whole, bones, points);

        source.setShape(shape);

        return shape;
    }

    /**
     * Runs a draw of the mob with a shape; the one before is put back after.
     *
     * @param shape {@code null} for none
     * @param root  the stack of the form, before anything of the mob
     */
    public static void during(MobShape shape, Matrix4f root, Runnable draw)
    {
        Scope previous = current;

        current = shape == null ? null : new Scope(shape, root);

        try
        {
            draw.run();
        }
        finally
        {
            current = previous;
        }
    }

    /**
     * Runs the renderer of the mob, with the points of what it writes where the shape of the draw in course leaves them.
     *
     * @param consumers where the mob is drawn
     * @param live      whether it is really drawn, in the order it is written, so an outline can ask for its cubes ({@link CutQuads})
     * @param draw      what is given to the renderer to write to instead
     */
    static void moving(VertexConsumerProvider consumers, boolean live, Consumer<VertexConsumerProvider> draw)
    {
        Scope scope = current;

        if (scope == null)
        {
            draw.accept(consumers);

            return;
        }

        if (scope.shape.points.isEmpty())
        {
            scope.provider = consumers;

            try
            {
                draw.accept(consumers);
            }
            finally
            {
                scope.provider = null;
            }

            return;
        }

        scope.moving = true;
        scope.noted = live;
        scope.provider = (layer) -> scope.buffer(consumers, layer);

        try
        {
            /* What is no part of a bone (the block of an enderman) goes with the whole mob */
            scope.with(scope.of(PieceReach.FORM), false, false, () -> draw.accept(scope.provider));
        }
        finally
        {
            scope.moving = false;
            scope.provider = null;
            scope.writing.clear();
        }
    }

    /** Whether the points of what the mob writes now are being moved, so a part has to say which one it is ({@link #part}). */
    public static boolean isMoving()
    {
        return current != null && current.moving;
    }

    /** @return what is done now to the points that are written, or {@code null} for nothing */
    public static GeometryStream stream()
    {
        return isMoving() ? current.now : null;
    }

    /**
     * Draws the cubes of a part whose points are moved.
     *
     * @param place where it is drawn ({@link #place})
     */
    public static void part(ModelPart part, MatrixStack.Entry place, Consumer<MatrixStack.Entry> draw)
    {
        /* The parts of a shield or a trident go with the item */
        if (current.item)
        {
            draw.accept(place);

            return;
        }

        current.with(current.of(part, place.getPositionMatrix()), true, false, () -> draw.accept(place));
    }

    /**
     * @param part a part of the mob, or {@code null} for an item it holds
     * @return the matrix that is done to it, in the space the stack started in, or {@code null}
     */
    public static Matrix4f stretch(ModelPart part)
    {
        if (current == null)
        {
            return null;
        }

        Matrix4f matrix = current.shape.whole != null ? current.shape.whole : current.shape.bones.get(MobPoseRenderContext.limbOf(current.item ? null : part));

        return matrix == null ? null : new Matrix4f(current.root).mul(matrix).mul(current.back);
    }

    /** @return the place a part is drawn at, as the matrix of its bone leaves it */
    public static MatrixStack.Entry place(ModelPart part, MatrixStack.Entry entry)
    {
        Matrix4f stretch = isInStack() ? null : stretch(part);

        if (stretch == null)
        {
            return entry;
        }

        MatrixStack stack = new MatrixStack();

        stack.peek().getPositionMatrix().set(entry.getPositionMatrix());
        stack.peek().getNormalMatrix().set(entry.getNormalMatrix());
        MatrixStackUtils.stretch(stack, stretch);

        return stack.peek();
    }

    /**
     * Draws an item the mob holds with the shape of the bone that holds it.
     *
     * @param measure measures the item where it is going to be drawn, before anything is done to it
     * @param queue   what the mob is drawn with: by the time it is run nobody knows what holds the item, so one with a shape is drawn now
     */
    public static void item(MatrixStack stack, Consumer<List<GeometryPiece.Part>> measure, OrderedRenderCommandQueue queue, Consumer<OrderedRenderCommandQueue> draw)
    {
        Matrix4f stretch = isInStack() ? null : stretch(null);

        if (!isMoving() && stretch == null || current.provider == null || current.item)
        {
            draw.accept(queue);

            return;
        }

        GeometryStream stream = isMoving() ? itemStream(measure) : null;

        stack.push();

        if (stretch != null)
        {
            MatrixStackUtils.stretch(stack, stretch);
        }

        try
        {
            current.with(stream, false, true, () -> EntityPreviewRenderHelper.renderTo(current.provider, draw));
        }
        finally
        {
            stack.pop();
        }
    }

    /** An item has sides of its own. */
    private static GeometryStream itemStream(Consumer<List<GeometryPiece.Part>> measure)
    {
        String bone = MobPoseRenderContext.limbOf(null);
        Points points = current.shape.points.get(bone);

        if (points == null)
        {
            return null;
        }

        List<GeometryPiece.Part> parts = new ArrayList<>();

        measure.accept(parts);

        GeometryPiece.Part item = parts.isEmpty() ? points.faces() : new GeometryPiece.Part(bone, parts.get(0).box(), new Matrix4f(current.back).mul(parts.get(0).matrix()));

        return points.stream(item, current.toDraw(bone));
    }

    /** Whether nothing is left to do to the matrices: it is there already, or the item that is drawn has it. */
    private static boolean isInStack()
    {
        return current == null || current.item || current.shape.whole != null;
    }

    /** Whether some of its points are moved, and not all of it by a matrix. */
    boolean movesPoints()
    {
        return !this.points.isEmpty();
    }

    /** @return the parts of the mob as they were drawn, for what is stuck to them; empty when they were not yet */
    GeometrySurface surface()
    {
        GeometrySurface surface = new GeometrySurface();

        for (Placed placed : this.parts.values())
        {
            if (placed.stream() != null)
            {
                placed.stream().addTo(surface);
            }
        }

        return surface;
    }

    private MobShape(Matrix4f whole, Map<String, Matrix4f> bones, Map<String, Points> points)
    {
        this.whole = whole;
        this.bones = bones;
        this.points = points;
    }
}
