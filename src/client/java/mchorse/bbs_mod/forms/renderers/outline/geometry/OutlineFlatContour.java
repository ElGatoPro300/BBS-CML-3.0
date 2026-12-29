package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.utils.FlatMesh;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySheet;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferBuilder.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.List;

/**
 * What a flat form (a billboard, an image, an extruded texture, a framebuffer) gives to the contour of an Outline (Visual): its quad, and the shells of its Outline (Geometry), by the
 * render layers each belongs to. The mask of the contour draws buffers with its own program, so both are made as buffers of the vertex format the flat draws use and handed to
 * {@link ModelOutlineRenderer}, which decides what each Visual outline reaches (see the output layer blueprint, OL6).
 */
public final class OutlineFlatContour
{
    private static final int OVERLAY = OutlineImmediateLayers.OVERLAY;

    private OutlineFlatContour()
    {}

    /** Gives the contour the quad of a flat form ({@link #quad}), with the texture its silhouette is read from. */
    public static void capture(MatrixStack drawStack, FlatMesh surface, Color color, int texture)
    {
        ModelOutlineRenderer.get().captureLayer(() ->
        {
            RenderSystem.setShaderTexture(0, texture);

            return quad(drawStack, surface, color);
        }, surface.outlined().holes());
    }

    /**
     * The quad of a flat form, both faces, in the space of the draw: what the contour of a form with no layer of its own is made from.
     *
     * @param color the colour of the vertices; its alpha is what the mask cuts by, unless the contour has an opacity of its own
     */
    private static BuiltBuffer quad(MatrixStack drawStack, FlatMesh whole, Color color)
    {
        FlatMesh surface = whole.outlined();
        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
        MatrixStack.Entry entry = drawStack.peek();

        for (int side = 0; side < 2; side++)
        {
            int[] order = side == 0 ? FlatMesh.FRONT : FlatMesh.BACK;

            surface.face(side == 0, side == 0 ? 1F : -1F, (quad) ->
            {
                for (int corner : order)
                {
                    int at = corner * GeometrySheet.CORNER;

                    builder.vertex(entry.getPositionMatrix(), quad[at], quad[at + 1], quad[at + 2])
                        .color(color.r, color.g, color.b, color.a)
                        .texture(surface.u(quad[at + 6], quad[at + 7]), surface.v(quad[at + 6], quad[at + 7]))
                        .overlay(surface.sheet().spot(quad[at + 6], quad[at + 7], OVERLAY))
                        .light(0)
                        .normal(entry.getNormalMatrix(), quad[at + 3], quad[at + 4], quad[at + 5])
                        .next();
                }
            });
        }

        return builder.endNullable();
    }

    /**
     * The shells of the Outline (Geometry) of a flat form in the silhouette of the Visual outlines that reach their render layers, by the same rule as every effect. Each group of shells
     * (the ones that belong to the same render layers) is its outermost layer: the ring around the image, which with the image is the silhouette of the group.
     *
     * @param still whether the image never changes, so the field of its silhouette is kept
     */
    public static void captureShells(Form form, MatrixStack drawStack, FlatMesh surface, Texture texture, boolean still)
    {
        if (texture != null)
        {
            captureShells(form, drawStack, surface, OutlineFlatImage.of(texture), still);
        }
    }

    /** The same for an image that is not a {@link Texture} of the mod (the atlas of the game, where the sprite of an item is). */
    public static void captureShells(Form form, MatrixStack drawStack, FlatMesh whole, OutlineFlatImage image, boolean still)
    {
        FlatMesh surface = whole.outlined();

        if (BBSRendering.isIrisShadowPass() || image == null)
        {
            return;
        }

        OutlineGeometryTable shells = OutlineGeometryModifiers.wholeTableOf(form);

        if (shells == null || shells.isEmpty())
        {
            return;
        }

        MatrixStack copy = new MatrixStack();

        copy.peek().getPositionMatrix().set(drawStack.peek().getPositionMatrix());
        copy.peek().getNormalMatrix().set(drawStack.peek().getNormalMatrix());

        ModelOutlineRenderer.get().captureFlatShells(shells, (membership) ->
        {
            float grow = growOf(form, membership);

            return grow <= 0F ? null : () -> ringBuffer(copy, surface, image, still, grow);
        }, surface.holes());
    }

    /** @return how far the outermost shell of a group stands from the image, in the units of the form, or 0 when the group draws nothing */
    private static float growOf(Form form, RenderLayerSet membership)
    {
        OutlineGeometryLayer layer = outermost(form, membership);

        return layer == null ? 0F : layer.inflate() / 16F;
    }

    /** @return the layer of the Outline (Geometry) of the form, among the ones of a group of shells, that stands farthest from the form, or {@code null} when the group draws nothing */
    static OutlineGeometryLayer outermost(Form form, RenderLayerSet membership)
    {
        List<OutlineGeometryLayer> layers = new ArrayList<>();
        OutlineGeometryLayer outermost = null;

        OutlineGeometryModifiers.onlyMembership(membership, () -> layers.addAll(OutlineImmediateLayers.layersOf(form, false)));

        for (OutlineGeometryLayer layer : layers)
        {
            if (outermost == null || layer.inflate() > outermost.inflate())
            {
                outermost = layer;
            }
        }

        return outermost;
    }

    /** The ring of the outermost shell, and the texture the mask reads (the silhouette of the image grown by the width) bound for the draw that follows. */
    private static BuiltBuffer ringBuffer(MatrixStack drawStack, FlatMesh surface, OutlineFlatImage image, boolean still, float grow)
    {
        /* The same mesh the shell is drawn with: hollow, with the UV that read the silhouette; the program reads its texture alpha, so no colour is asked of it */
        OutlineFlatPass.Prepared prepared = OutlineFlatPass.prepare(null, true, false, true, null, surface, image, still, grow, 1, false, null);

        return OutlineFlatPass.buffer(drawStack, drawStack.peek().getPositionMatrix(), surface.sheet(), prepared.mesh(), null, new float[] {1F, 1F, 1F, 1F}, 0, true);
    }
}
