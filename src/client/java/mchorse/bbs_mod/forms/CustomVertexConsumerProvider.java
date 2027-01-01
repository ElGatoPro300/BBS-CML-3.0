package mchorse.bbs_mod.forms;

import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.client.rendering.holes.HoleTarget;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.client.rendering.holes.PlacedLayer;
import mchorse.bbs_mod.client.rendering.soft.FadedPrograms;
import mchorse.bbs_mod.forms.renderers.mob.DiscardingVertexConsumer;
import mchorse.bbs_mod.forms.renderers.mob.MobQuadSorter;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineMobShells;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.modifiers.bevel.EdgeAmount;
import mchorse.bbs_mod.modifiers.bevel.RoundingVertexConsumer;
import mchorse.bbs_mod.modifiers.geometry.CutQuads;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.util.BufferAllocator;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;
import java.util.SequencedMap;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Immediate vertex consumer with optional per-draw layer hijack and color substitute.
 *
 * <p>Layer hijack callbacks are thread-local so an aborted form draw cannot leave a
 * stale {@link RenderLayer} hook for later draws (Phase D4).</p>
 */
public class CustomVertexConsumerProvider extends VertexConsumerProvider.Immediate
{
    private static final ThreadLocal<Consumer<RenderLayer>> RUNNABLES = new ThreadLocal<>();
    private static RenderLayer lastLayer;

    private Function<VertexConsumer, VertexConsumer> substitute;
    private Function<RenderLayer, RenderLayer> layerSubstitute;
    private GeometryStream stream;
    /** How much the edges of what is drawn now are rounded, or {@code null}. */
    private EdgeAmount rounding;
    /** The ones that wait for the boxes to be whole. */
    private List<RoundingVertexConsumer> boxes = new ArrayList<>();
    /** The holes of what is drawn now, when it has a picture of its own for them, or {@code null}. */
    private Holes holes;
    private boolean ui;
    /** Whether the draw in progress only says where its points go ({@link #foresee}). */
    private boolean tracing;

    public static void drawLayer(RenderLayer layer)
    {
        StencilFormFramebuffer.rebindActive();

        Consumer<RenderLayer> runnable = RUNNABLES.get();

        if (runnable != null)
        {
            runnable.accept(layer);
        }

        StencilFormFramebuffer.rebindActive();
        FadedPrograms.replaceOfLayer();

        /* The texture the layer draws with now (the hook may have bound the one of the form): the outline of a mob reads it for the cuboids put in this layer */
        OutlineMobShells.noteTexture(layer, RenderSystem.getShaderTexture(0));
    }

    /** @return the layer the last buffer was asked for, which the cuboid that is about to be drawn goes into */
    public static RenderLayer lastLayer()
    {
        return lastLayer;
    }

    public static void hijackVertexFormat(Consumer<RenderLayer> runnable)
    {
        RUNNABLES.set(runnable);
    }

    /** @return the hook that is set for the draw in progress, or {@code null} (to compose another one with it) */
    public static Consumer<RenderLayer> getHijack()
    {
        return RUNNABLES.get();
    }

    public static void clearRunnables()
    {
        RUNNABLES.remove();
    }

    public CustomVertexConsumerProvider(BufferAllocator allocator, SequencedMap<RenderLayer, BufferAllocator> layers)
    {
        super(allocator, layers);
    }

    public void setSubstitute(Function<VertexConsumer, VertexConsumer> substitute)
    {
        this.substitute = substitute;

        if (this.substitute == null)
        {
            RecolorVertexConsumer.clearActiveColor();
        }
    }

    /**
     * Draws every layer that is asked for as another one: the function returns the layer to use, or {@code null} to leave
     * that layer's vertices out (a glint-only redraw of an item drops the vanilla glint it already drew).
     */
    public void setLayerSubstitute(Function<RenderLayer, RenderLayer> layerSubstitute)
    {
        this.layerSubstitute = layerSubstitute;
    }

    /**
     * Runs a draw whose points the geometry modifiers move. It has a place of its own and not the one of the tint, which many draws set and take away.
     *
     * @param stream what is done to them, or {@code null} for nothing
     */
    public void deforming(GeometryStream stream, Runnable draw)
    {
        GeometryStream previous = this.stream;

        if (previous != null)
        {
            previous.flush();
        }

        this.stream = stream;

        try
        {
            draw.run();

            if (stream != null)
            {
                stream.close();
            }
        }
        finally
        {
            this.stream = previous;
        }
    }

    /**
     * Runs a draw whose points are where they have to be already, and that has a picture of its own for what it loses. It gives an overlay to all its vertices.
     *
     * @param holes {@code null} for nothing
     */
    public void holed(Holes holes, Runnable draw)
    {
        Holes previous = this.holes;

        this.holes = holes;

        try
        {
            this.deforming(null, draw);
        }
        finally
        {
            this.holes = previous;
        }
    }

    /**
     * For a draw that went to a queue: what is stuck to it is drawn before, and has to know where its points are going to be. The draw is made with nothing written, and only when something asks;
     * what is worked out serves for the one that waits too.
     *
     * @param draw writes the same points to this provider, with no state of its own
     */
    public void foresee(Runnable draw)
    {
        GeometryStream stream = this.stream;

        if (stream != null)
        {
            stream.foresee(() -> this.trace(stream, draw));
        }
    }

    private void trace(GeometryStream stream, Runnable draw)
    {
        boolean previous = this.tracing;

        this.tracing = true;

        try
        {
            OutlineMobShells.without(() -> this.deforming(stream, draw));
        }
        finally
        {
            this.tracing = previous;
        }
    }

    /**
     * Runs a draw whose boxes have their edges rounded, before anything else is done to their points. A draw that waits in a queue has to do it inside.
     *
     * @param amount {@code null} for sharp ones
     */
    public void rounding(EdgeAmount amount, Runnable draw)
    {
        EdgeAmount previous = this.rounding;
        List<RoundingVertexConsumer> waiting = this.boxes;

        this.flushBoxes();
        this.boxes = new ArrayList<>();
        this.rounding = amount;

        try
        {
            draw.run();
            this.flushBoxes();
        }
        finally
        {
            this.boxes = waiting;
            this.rounding = previous;
        }
    }

    /** @return how much the edges of what is drawn now are rounded, or {@code null} for nothing */
    public EdgeAmount getRounding()
    {
        return this.rounding;
    }

    private void flushBoxes()
    {
        this.boxes.forEach(RoundingVertexConsumer::flush);
    }

    /** Whether nothing of what is written now is drawn: it only says where its points go. */
    public boolean isTracing()
    {
        return this.tracing;
    }

    /** @return what is done to the points of the draw in progress, for one that is going to wait in a queue, or {@code null} */
    public GeometryStream getStream()
    {
        return this.stream;
    }

    public void setUI(boolean ui)
    {
        this.ui = ui;
    }

    public boolean isUI()
    {
        return this.ui;
    }

    @Override
    public VertexConsumer getBuffer(RenderLayer renderLayer)
    {
        VertexConsumer buffer = this.getBuffer(renderLayer, this.stream == null ? this.holes != null : this.stream.isHoled());

        if (this.rounding == null || renderLayer.getDrawMode() != VertexFormat.DrawMode.QUADS)
        {
            return buffer;
        }

        RoundingVertexConsumer rounded = new RoundingVertexConsumer(buffer, this.rounding);

        this.boxes.add(rounded);

        return rounded;
    }

    /** @param holed whether what is going to be written can lose something, and gives all its vertices an overlay to say where if the layer it goes to asks for it ({@link HoleTarget#needsPlace}) */
    public VertexConsumer getBuffer(RenderLayer renderLayer, boolean holed)
    {
        this.flushBoxes();

        if (this.tracing)
        {
            return this.stream == null || renderLayer.getDrawMode() != VertexFormat.DrawMode.QUADS ? DiscardingVertexConsumer.create() : this.stream.wrap(DiscardingVertexConsumer.create());
        }

        /* Asking for another layer closes (draws) the buffer of the previous one: what a translucent mob has recorded for it must be written first. */
        MobQuadSorter.flushActive();

        if (this.stream != null)
        {
            this.stream.flush();
        }

        if (this.layerSubstitute != null)
        {
            RenderLayer mapped = this.layerSubstitute.apply(renderLayer);

            if (mapped == null)
            {
                return DiscardingVertexConsumer.create();
            }

            renderLayer = mapped;
        }

        if (holed && renderLayer.getDrawMode() == VertexFormat.DrawMode.QUADS)
        {
            renderLayer = PlacedLayer.of(renderLayer);
        }

        lastLayer = renderLayer;

        if (HoleBatch.ownOf(renderLayer) != (this.stream == null ? this.holes : null))
        {
            /* What has a picture of its own shares its draw with nothing */
            this.draw(renderLayer);
            HoleBatch.forget(renderLayer);
        }

        VertexConsumer buffer = super.getBuffer(renderLayer);

        HoleTarget.note(renderLayer, null);

        if (this.substitute != null)
        {
            VertexConsumer apply = this.substitute.apply(buffer);

            if (apply != null)
            {
                buffer = apply;
            }
        }

        /* Only faces can be cut: a layer of lines goes as it is */
        return this.stream == null || renderLayer.getDrawMode() != VertexFormat.DrawMode.QUADS ? buffer : this.stream.wrap(buffer, CutQuads.of(renderLayer), HoleTarget.take());
    }

    public void draw()
    {
        this.flushBoxes();
        this.boxes.clear();

        if (this.stream != null)
        {
            this.stream.close();
        }

        if (this.tracing)
        {
            return;
        }

        super.draw();

        if (this.ui)
        {
            /* Force back the depth func because it seems like stuff rendered by a vertex
             * consumer is resetting the depth func to GL_LESS, and since this vertex consumer
             * is designed  */
            RenderSystem.depthFunc(GL11.GL_ALWAYS);
        }
    }
}
