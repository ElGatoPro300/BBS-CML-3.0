package mchorse.bbs_mod.client.renderer;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.RenderPipelines.SkyParameters;
import net.minecraft.client.renderer.SkyRenderer;

import org.joml.Matrix4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

/** A picture around the camera, instead of the sky. */
public final class SkyPictureRenderer
{
    /** The one of the sun: an image with nothing else. */
    private static final RenderPipeline PIPELINE = RenderPipelines.sky(new SkyParameters(SkyRenderer.SkyElement.CELESTIAL));
    /** Where a picture on the screen is: at 0, which is the edge of what is seen since 26.2, a rounding of the matrices cuts half of it. */
    private static final float DEPTH = 0.5F;
    private static final float RADIUS = 50F;
    private static final int DETAIL = 32;
    /**
     * The sides of a box: the column and the row in the unfolded picture, and the corners, from the one of the left and the top
     * around the picture, as east, up and south.
     */
    private static final int[][] SIDES = {
        {1, 0, 1, 1, -1, 1, 1, 1, 1, -1, 1, 1, -1, -1},
        {2, 0, -1, 1, 1, -1, 1, -1, -1, -1, -1, -1, -1, 1},
        {0, 0, 1, 1, 1, -1, 1, 1, -1, -1, 1, 1, -1, 1},
        {0, 1, -1, 1, -1, 1, 1, -1, 1, -1, -1, -1, -1, -1},
        {1, 1, 1, 1, -1, -1, 1, -1, -1, 1, 1, 1, 1, 1},
        {2, 1, 1, -1, 1, -1, -1, 1, -1, -1, -1, 1, -1, -1}
    };

    /** @return whether there is one, so the sky is not drawn */
    public static boolean isShown()
    {
        return getShape(BBSRendering.getSkyLink(SkyCurves.PICTURE)) != SkyCurves.Shape.NONE;
    }

    private static SkyCurves.Shape getShape(Link link)
    {
        return link == null ? SkyCurves.Shape.NONE : SkyCurves.Shape.of(BBSRendering.getSkyNumber(SkyCurves.PICTURE_SHAPE));
    }

    /** @param target what the sky is drawn over */
    public static void render(RenderTarget target, Matrix4f projection)
    {
        Link link = BBSRendering.getSkyLink(SkyCurves.PICTURE);
        SkyCurves.Shape shape = getShape(link);

        if (shape == SkyCurves.Shape.NONE)
        {
            return;
        }

        Double rotation = BBSRendering.getSkyNumber(SkyCurves.PICTURE_ROTATION);
        Texture texture = BBSModClient.getTextures().getTexture(link);
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        /* What is drawn here goes through the view of the camera, and a flat picture stays on the screen */
        Matrix4f model = shape == SkyCurves.Shape.FLAT ? new Matrix4f() : new Matrix4f(BBSRendering.camera).rotateY((float) Math.toRadians(rotation == null ? 0D : rotation));
        Matrix4f place = new Matrix4f(BBSRendering.getModelViewMatrix()).invert().mul(model);

        switch (shape)
        {
            case SPHERE -> addSphere(builder, place);
            case BOX -> addBox(builder, place, false);
            case UNFOLDED_BOX -> addBox(builder, place, true);
            default -> addScreen(builder, place);
        }

        RenderSystem.backupProjectionMatrix();

        try (RenderPassState state = new RenderPassState(); GlState.WriteScope writes = GlState.overrideWrites(false, null))
        {
            Framebuffer.bindMinecraft(target);
            BBSRendering.setProjectionMatrix(shape == SkyCurves.Shape.FLAT ? new Matrix4f() : projection, ProjectionType.PERSPECTIVE);
            GlState.disableDepthTest();
            GlState.disableCull();
            GlState.disableBlend();
            ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
            ShaderDrawScope.setShaderTexture(0, texture.id);
            ImmediateDraw.draw(builder.buildOrThrow(), PIPELINE, true);
        }
        finally
        {
            RenderSystem.restoreProjectionMatrix();
        }
    }

    private static void addScreen(BufferBuilder builder, Matrix4f place)
    {
        builder.addVertex(place, -1F, 1F, DEPTH).setUv(0F, 0F);
        builder.addVertex(place, -1F, -1F, DEPTH).setUv(0F, 1F);
        builder.addVertex(place, 1F, -1F, DEPTH).setUv(1F, 1F);
        builder.addVertex(place, 1F, 1F, DEPTH).setUv(1F, 0F);
    }

    private static void addSphere(BufferBuilder builder, Matrix4f place)
    {
        for (int i = 0; i < DETAIL; i++)
        {
            for (int j = 0; j < DETAIL; j++)
            {
                addPoint(builder, place, i, j);
                addPoint(builder, place, i, j + 1);
                addPoint(builder, place, i + 1, j + 1);
                addPoint(builder, place, i + 1, j);
            }
        }
    }

    private static void addPoint(BufferBuilder builder, Matrix4f place, int column, int row)
    {
        float x = column / (float) DETAIL;
        float y = row / (float) DETAIL;
        double around = x * Math.PI * 2D;
        double down = y * Math.PI;
        double side = Math.sin(down) * RADIUS;

        builder.addVertex(place, (float) (Math.sin(around) * side), (float) (Math.cos(down) * RADIUS), (float) (Math.cos(around) * side)).setUv(1F - x, y);
    }

    /** @param unfolded whether each side has its own part of the picture */
    private static void addBox(BufferBuilder builder, Matrix4f place, boolean unfolded)
    {
        for (int[] side : SIDES)
        {
            float width = unfolded ? 1F / 3F : 1F;
            float height = unfolded ? 0.5F : 1F;
            float left = unfolded ? side[0] * width : 0F;
            float top = unfolded ? side[1] * height : 0F;

            for (int i = 0; i < 4; i++)
            {
                int at = 2 + i * 3;

                builder.addVertex(place, side[at] * RADIUS, side[at + 1] * RADIUS, side[at + 2] * RADIUS)
                    .setUv(left + (i == 1 || i == 2 ? width : 0F), top + (i > 1 ? height : 0F));
            }
        }
    }

    private SkyPictureRenderer()
    {}
}
