package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;

import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4f;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.Collections;
import java.util.List;

/**
 * The part that the forms with no model to cache a shell of share: the mob, whose cuboids are collected while it is drawn, and the flat forms,
 * whose shell is a box made from the rectangle. For the layers of the Form scope of a form, outermost first, it sets up the program (the vanilla one of
 * the pack with a white texture under a pack, the own one otherwise), the state and the color of each layer, and leaves the geometry of one layer to
 * the caller. Everything it changes is put back. Render thread only.
 */
public final class OutlineImmediateLayers
{
    /** Draws the shell of one layer: the program is set up and the color is final. */
    @FunctionalInterface
    public interface Geometry
    {
        /**
         * @param grow  how far the shell stands from the form, in blocks (the inflate of the layer over 16)
         * @param color the color of the layer as the program takes it, with the opacity applied
         * @param layer the layer, for what the geometry needs of its style (whether it is luminous)
         */
        void draw(CompiledShaderProgram program, float grow, float[] color, OutlineGeometryLayer layer);
    }

    /**
     * The space of the form that the gradient and the hue of the rainbow are measured in, for a geometry that has one (a flat form; a mob has none and its
     * rainbow is one color).
     */
    public interface Space
    {
        /** @return the matrix that takes a position of the geometry as it is drawn to the space of the form */
        Matrix4f toForm();

        /** @return the box of the form grown by the width of a layer, so the coordinate of the gradient covers the whole outline */
        ColorBounds bounds(float grow);
    }

    /** Draws one layer with its own painting (see {@link OutlineLayerPaint}): the program is set up, the color is not. */
    @FunctionalInterface
    public interface Painted
    {
        /**
         * @param pack whether the program is the vanilla one of a shader pack, which only reads the color of the vertices
         */
        void draw(CompiledShaderProgram program, boolean pack, OutlineGeometryLayer layer);
    }

    private static boolean depthOnlyPass;

    private OutlineImmediateLayers()
    {}

    /** @return the table of the outline of the form, or {@code null} while the draw is inert (picking, the shadow map) or there is none */
    public static OutlineGeometryTable tableOf(Form form, boolean picking)
    {
        if (picking || BBSRendering.isIrisShadowPass() || BBSShaders.getOutlineGeometry() == null)
        {
            return null;
        }

        return OutlineGeometryModifiers.tableOf(form);
    }

    /** @return the layers of the Form scope of the form from the outermost to the innermost, or none while the draw is inert (picking, the shadow map) */
    public static List<OutlineGeometryLayer> layersOf(Form form, boolean picking)
    {
        if (picking || BBSRendering.isIrisShadowPass() || BBSShaders.getOutlineGeometry() == null)
        {
            return List.of();
        }

        OutlineGeometryTable table = OutlineGeometryModifiers.tableOf(form);
        List<OutlineGeometryLayer> layers = table == null ? List.of() : table.formLayers();

        /* The order they are drawn in: the outermost first */
        Collections.reverse(layers);

        return layers;
    }

    /**
     * @param opacity    the opacity the form is drawn with, which the alpha of every style is multiplied by
     * @param writeDepth whether the shell writes depth (a draw that is replayed from a queue leaves it alone: the depth waits for the order of the queue)
     */
    public static void run(List<OutlineGeometryLayer> layers, float opacity, boolean writeDepth, Geometry geometry)
    {
        run(layers, opacity, writeDepth, null, geometry);
    }

    /** @param space where the gradient is measured, or {@code null} for a geometry with no space of the form */
    public static void run(List<OutlineGeometryLayer> layers, float opacity, boolean writeDepth, Space space, Geometry geometry)
    {
        if (layers.isEmpty())
        {
            return;
        }

        /* Under a shader pack: the vanilla program of the pack, with a white texture (see OutlineGeometryRenderer) */
        boolean pack = OutlineAfterComposite.usesPackProgram();
        boolean opaque = depthOnlyPass || OutlineGeometryPaint.isOpaque(layers, opacity);
        CompiledShaderProgram program = pack ? OutlineGeometryPaint.packProgram(opaque) : BBSShaders.getOutlineGeometry();

        if (program == null)
        {
            return;
        }

        int bound = RenderSystem.getShaderTexture(0);

        OutlineGlState saved = OutlineGlState.capture();
        CompiledShaderProgram previousShader = RenderSystem.getShader();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(writeDepth);
        RenderSystem.enableCull();

        if (pack)
        {
            RenderSystem.setShaderTexture(0, OutlineGeometryPaint.WHITE);
        }

        try
        {
            Uniform view = program.getUniform("ViewRotationMat");

            if (!pack && view != null)
            {
                view.set(InverseView.get());
            }

            if (!pack)
            {
                /* These shells are not textured yet */
                OutlineGeometryPaint.noTexture(program);
                OutlineGeometryPaint.lit(program, false);
            }

            for (OutlineGeometryLayer layer : layers)
            {
                float[] color = pack ? OutlineGeometryPaint.flat(layer.style(), opacity) : OutlineGeometryPaint.apply(program, layer.style(), opacity, space == null ? null : space::toForm, space == null ? null : space.bounds(layer.inflate() / 16F));

                if (color != null)
                {
                    OutlineGeometryPaint.layer(layer.style(), () -> geometry.draw(program, layer.inflate() / 16F, color, layer));
                }
            }
        }
        finally
        {
            /* The first texture is put back with a pack or without one: the layers of a flat form bind the silhouette of its image (a hollow one, transparent inside the image), and left bound it
             * was the texture of what is drawn next (the body of an extruded form, which vanished) */
            RenderSystem.setShaderTexture(0, bound);
            OutlineGeometryPaint.emissionOff(program);

            saved.restore();

            if (previousShader != null)
            {
                RenderSystem.setShader(previousShader);
            }
        }
    }

    /**
     * The same state and program as {@link #run}, for a geometry that paints its layers itself ({@link OutlineLayerPaint}): the color, the image, the gradient and the glow of each layer
     * are the painter's, and the first texture and the flags of the own program are put back when it is done.
     *
     * @param writeDepth whether the shell writes depth (a draw that is replayed from a queue leaves it alone: the depth waits for the order of the queue)
     */
    public static void runPainted(List<OutlineGeometryLayer> layers, boolean writeDepth, Painted painted)
    {
        runPainted(layers, 1F, writeDepth, painted);
    }

    /** Same as {@link #runPainted(List, boolean, Painted)}, with the opacity of the draw so opaque passes can use the cutout shader under a pack. */
    public static void runPainted(List<OutlineGeometryLayer> layers, float opacity, boolean writeDepth, Painted painted)
    {
        BBSModClient.getSoftTransparency().getFade().during(opacity * OutlineGeometryPaint.lowestAlpha(layers), () -> paint(layers, opacity, writeDepth, painted));
    }

    private static void paint(List<OutlineGeometryLayer> layers, float opacity, boolean writeDepth, Painted painted)
    {
        if (layers.isEmpty())
        {
            return;
        }

        boolean pack = OutlineAfterComposite.usesPackProgram();
        boolean opaque = depthOnlyPass || OutlineGeometryPaint.isOpaque(layers, opacity);
        CompiledShaderProgram program = pack ? OutlineGeometryPaint.packProgram(opaque) : BBSShaders.getOutlineGeometry();

        if (program == null)
        {
            return;
        }

        int bound = RenderSystem.getShaderTexture(0);
        OutlineGlState saved = OutlineGlState.capture();
        CompiledShaderProgram previousShader = RenderSystem.getShader();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(writeDepth);
        RenderSystem.enableCull();

        try
        {
            Uniform view = program.getUniform("ViewRotationMat");

            if (!pack && view != null)
            {
                view.set(InverseView.get());
            }

            for (OutlineGeometryLayer layer : layers)
            {
                painted.draw(program, pack, layer);
            }
        }
        finally
        {
            OutlineGeometryPaint.emissionOff(program);

            if (!pack)
            {
                OutlineGeometryPaint.noTexture(program);
                OutlineGeometryPaint.lit(program, false);
                OutlineGeometryPaint.mask(program, false);
            }

            RenderSystem.setShaderTexture(0, bound);
            saved.restore();

            if (previousShader != null)
            {
                RenderSystem.setShader(previousShader);
            }
        }
    }

    /** Runs a draw of shells that writes only their depth, so the color drawn after it is the one of the nearest shell of each pixel (inner lines that fade would add up where they cross). */
    static void depthOnly(Runnable draw)
    {
        boolean previous = depthOnlyPass;

        depthOnlyPass = true;
        RenderSystem.colorMask(false, false, false, false);

        try
        {
            draw.run();
        }
        finally
        {
            depthOnlyPass = previous;
            RenderSystem.colorMask(true, true, true, true);
            /* Inside a framebuffer form the extra attachments stay closed for what is not the program of the model (see FramebufferEmission) */
            FramebufferEmission.afterDraw();
        }
    }

    /** The overlay and light every vertex of these shells carries: the program lights nothing. */
    public static final int OVERLAY = OverlayTexture.NO_OVERLAY;
}
