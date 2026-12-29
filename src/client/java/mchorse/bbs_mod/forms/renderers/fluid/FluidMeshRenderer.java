package mchorse.bbs_mod.forms.renderers.fluid;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.client.rendering.holes.HoleTextures;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidParameters;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidSurface;
import mchorse.bbs_mod.graphics.BbsRenderPipelines;
import mchorse.bbs_mod.graphics.FormLighting;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySheet;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySurface;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoleOrder;
import mchorse.bbs_mod.modifiers.geometry.mesh.SheetPicture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import org.joml.Vector3f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

import java.util.function.Supplier;

/** A complete material/geometry draw independent of the form's temporary animation Values. */
public final class FluidMeshRenderer
{
    /** The corners of a quad in the order of its triangles: the surface looks up from its plane, and a sphere out of it. */
    private static final int[] PLANE = {0, 1, 3, 3, 1, 2};
    private static final int[] SPHERE = {1, 0, 3, 1, 3, 2};
    private static final float[] WHOLE = {0F, 0F, 0F, 0F, 1F, 0F, 1F, 1F, 0F, 1F, 0F, 0F};

    /** What the vertices have besides their place. */
    private record Paint(PoseStack.Pose entry, float red, float green, float blue, float alpha, boolean plain, int overlay, int light)
    {
        /** @param rest where the surface looked before anything was done to it: its relief is not the one of what moves it */
        private void write(BufferBuilder builder, Vector3f point, Vector3f normal, Vector3f rest, float u, float v, int overlay)
        {
            /* Preserve readable surface relief even when the native pass has no directional lights. */
            float shade = this.plain ? 1F : Math.max(0.3F, Math.min(1.5F, 0.82F + 0.18F * Math.abs(rest.y) + 1.1F * rest.x + 0.7F * rest.z));

            normal.mul(this.entry.normal()).normalize();
            builder.addVertex(this.entry.pose(), point.x, point.y, point.z)
                .setColor(Math.min(1F, this.red * shade), Math.min(1F, this.green * shade), Math.min(1F, this.blue * shade), this.alpha)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(this.light)
                .setNormal(normal.x, normal.y, normal.z);
        }
    }

    private FluidMeshRenderer()
    {}

    /** @return the one its blocks are of. The end of a smear can be the top of a wave. If not, the waves would only make another picture in each frame */
    private static GeometrySheet holedSheet(FluidSurface surface, HoleOrder order)
    {
        return order.isPlaced() ? surface.sheet() : surface.stillSheet();
    }

    /** Says where the surface goes, for what is stuck to it. */
    private static void note(FluidSurface surface, BoneDeform deform)
    {
        GeometrySheet sheet = surface.sheet();

        FormUtilsClient.getProvider().getStream().note(FluidMeshRenderer.class, (all) ->
        {
            HoleOrder order = HoleOrder.of(deform);
            GeometrySurface.Faces faces = sheet.faces(deform, order == null ? null : holedSheet(surface, order), false, false, true);

            if (faces != null)
            {
                all.add(faces, deform.toRoot());
            }
        });
    }

    /** The same for a draw that comes later. */
    public static void trace(FluidSurface surface, PoseStack stack)
    {
        GeometryStream stream = FormUtilsClient.getProvider().getStream();
        BoneDeform deform = stream == null ? null : stream.within(stack.last().pose());

        if (deform != null)
        {
            note(surface, deform);
        }
    }

    /**
     * The surface as the geometry modifiers leave its points.
     *
     * @param picture what is left out when it is drawn, or {@code null} for nothing
     */
    private static void deformed(BufferBuilder builder, Paint paint, GeometrySheet rest, BoneDeform deform, boolean sphere, SheetPicture picture)
    {
        Vector3f point = new Vector3f();
        Vector3f normal = new Vector3f();
        Vector3f before = new Vector3f();

        rest.shaped(deform).write(WHOLE, 0F, 0F, 1F, (quad) ->
        {
            for (int corner : sphere ? SPHERE : PLANE)
            {
                int at = corner * GeometrySheet.CORNER;

                rest.at(quad[at + 6], quad[at + 7], point, before);
                point.set(quad[at], quad[at + 1], quad[at + 2]);
                normal.set(quad[at + 3], quad[at + 4], quad[at + 5]);
                paint.write(builder, point, normal, before, quad[at + 6], quad[at + 7], picture == null ? paint.overlay() : picture.spot(quad[at + 6], quad[at + 7]));
            }
        });
    }

    public static void draw(
        FluidSurface surface,
        PoseStack stack,
        Supplier<RenderPipeline> shader,
        int overlay,
        int light,
        Link texture,
        Color color,
        boolean sphere,
        boolean picking
    )
    {
        draw(surface, stack, shader, overlay, light, texture, color, sphere, picking, false);
    }

    /** @param queued whether the draw is replayed from the soft queue, which sets the depth mask of the entry itself */
    public static void draw(FluidSurface surface, PoseStack stack, Supplier<RenderPipeline> shader, int overlay,
        int light, Link texture, Color color, boolean sphere, boolean picking, boolean queued)
    {
        try (RenderPassState state = new RenderPassState())
        {
            if (texture == null || BBSModClient.getTextures().getTexture(texture) == null)
            {
                texture = Link.assets("textures/fluid.png");
            }

            BBSModClient.getTextures().bindTexture(texture);
            FormLighting.get().entity();

            RenderPipeline program = shader.get();
            GlState._enableDepthTest();

            if (sphere)
            {
                GlState._enableCull();
            }
            else
            {
                GlState._disableCull();
            }

            if (picking)
            {
                GlState._disableBlend();
            }
            else
            {
                GlState._enableBlend();
                GlState._blendFuncSeparate(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO);
            }

            float red = FluidParameters.finite(color.r, 1F, 0F, 1F);
            float green = FluidParameters.finite(color.g, 1F, 0F, 1F);
            float blue = FluidParameters.finite(color.b, 1F, 0F, 1F);
            float alpha = FluidParameters.finite(color.a, 1F, 0F, 1F);

            BufferBuilder builder = Tesselator.getInstance().begin(
                PrimitiveTopology.TRIANGLES,
                DefaultVertexFormat.ENTITY
            );
            Paint paint = new Paint(stack.last(), red, green, blue, alpha, sphere || picking, overlay, light);
            GeometryStream stream = FormUtilsClient.getProvider().getStream();
            BoneDeform deform = stream == null ? null : stream.within(stack.last().pose());

            HoleOrder order = deform != null && Holes.areSupportedBy(program) ? HoleOrder.of(deform) : null;
            SheetPicture picture = order == null ? null : holedSheet(surface, order).picture(deform, false, false, stream.pictures());

            if (deform == null)
            {
                Vector3f point = new Vector3f();
                Vector3f normal = new Vector3f();

                for (int vertex : surface.indices())
                {
                    int i = vertex * 3;

                    point.set(surface.positions()[i], surface.positions()[i + 1], surface.positions()[i + 2]);
                    normal.set(surface.normals()[i], surface.normals()[i + 1], surface.normals()[i + 2]);
                    paint.write(builder, point, normal, normal, surface.uv()[vertex * 2], surface.uv()[vertex * 2 + 1], overlay);
                }
            }
            else
            {
                note(surface, deform);
                deformed(builder, paint, surface.sheet(), deform, sphere, picture);
            }

            MeshData built = builder.build();

            Holes holes = built == null || picture == null ? null : new Holes(HoleTextures.of(picture.picture()), picture.amounts());

            if (holes != null)
            {
                holes.begin(program, overlay);
            }

            if (built != null)
            {
                RenderPipeline pipeline = BBSShaders.pipelineOf(program);

                if (sphere && pipeline == BbsRenderPipelines.ENTITY_TRANSLUCENT)
                {
                    pipeline = BbsRenderPipelines.ENTITY_TRANSLUCENT_CULL;
                }

                ImmediateDraw.draw(built, pipeline, !picking);
            }

            if (holes != null)
            {
                holes.finish();
            }
        }
    }
}
