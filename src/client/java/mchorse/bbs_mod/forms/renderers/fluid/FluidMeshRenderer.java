package mchorse.bbs_mod.forms.renderers.fluid;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.rendering.holes.HoleTextures;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidParameters;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidSurface;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.DeformedMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySheet;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoleOrder;
import mchorse.bbs_mod.modifiers.geometry.mesh.HolePictures;
import mchorse.bbs_mod.modifiers.geometry.mesh.SheetPicture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.function.Supplier;

/** A complete material/geometry draw independent of the form's temporary animation Values. */
public final class FluidMeshRenderer
{
    /** The corners of a quad in the order of its triangles: the surface looks up from its plane, and a sphere out of it. */
    private static final int[] PLANE = {0, 1, 3, 3, 1, 2};
    private static final int[] SPHERE = {1, 0, 3, 1, 3, 2};
    private static final float[] WHOLE = {0F, 0F, 0F, 0F, 1F, 0F, 1F, 1F, 0F, 1F, 0F, 0F};

    /** What the vertices have besides their place. */
    private record Paint(MatrixStack.Entry entry, float red, float green, float blue, float alpha, boolean plain, int overlay, int light)
    {
        /** @param rest where the surface looked before anything was done to it: its relief is not the one of what moves it */
        private void write(BufferBuilder builder, Vector3f point, Vector3f normal, Vector3f rest, float u, float v, int overlay)
        {
            /* Preserve readable surface relief even when the native pass has no directional lights. */
            float shade = this.plain ? 1F : Math.max(0.3F, Math.min(1.5F, 0.82F + 0.18F * Math.abs(rest.y) + 1.1F * rest.x + 0.7F * rest.z));

            normal.mul(this.entry.getNormalMatrix()).normalize();
            builder.vertex(this.entry.getPositionMatrix(), point.x, point.y, point.z)
                .color(Math.min(1F, this.red * shade), Math.min(1F, this.green * shade), Math.min(1F, this.blue * shade), this.alpha)
                .texture(u, v)
                .overlay(overlay)
                .light(this.light)
                .normal(normal.x, normal.y, normal.z);
        }
    }

    private FluidMeshRenderer()
    {}

    /** @return what the surface loses, told apart, or {@code null} when it loses nothing, or that cannot be told */
    private static SheetPicture pictureOf(FluidSurface surface, BoneDeform deform, HolePictures known)
    {
        HoleOrder order = HoleOrder.of(deform);

        if (order == null)
        {
            return null;
        }

        /* The end of a smear can be the top of a wave. If not, the waves would only make another picture in each frame */
        return (order.isPlaced() ? surface.sheet() : surface.stillSheet()).picture(deform, false, false, known);
    }

    /** @param moved gives the surface with what it loses out of it */
    private static void note(Supplier<GeometrySheet> moved, BoneDeform deform)
    {
        GeometryStream stream = FormUtilsClient.getProvider().getStream();

        if (stream != null)
        {
            stream.note(FluidMeshRenderer.class, (surface) ->
            {
                DeformedMesh faces = moved.get().faces(true);

                if (faces != null)
                {
                    surface.add(faces, deform.toRoot());
                }
            });
        }
    }

    /** Says where the surface goes for a draw that comes later, for what is stuck to it. */
    public static void trace(FluidSurface surface, MatrixStack stack)
    {
        GeometryStream stream = FormUtilsClient.getProvider().getStream();
        BoneDeform deform = stream == null ? null : stream.within(stack.peek().getPositionMatrix());

        if (deform != null)
        {
            GeometrySheet moved = surface.sheet().moved(deform, false, false);

            note(() -> moved, deform);
        }
    }

    /**
     * The surface as the geometry modifiers leave its points.
     *
     * @param picture what is left out when it is drawn, or {@code null} when that is not in what is written
     */
    private static void deformed(BufferBuilder builder, Paint paint, GeometrySheet rest, BoneDeform deform, boolean sphere, SheetPicture picture)
    {
        Vector3f point = new Vector3f();
        Vector3f normal = new Vector3f();
        Vector3f before = new Vector3f();

        GeometrySheet moved = picture == null ? rest.moved(deform, false, false) : rest.shaped(deform);

        note(picture == null ? () -> moved : () -> rest.moved(deform, false, false), deform);
        moved.write(WHOLE, 0F, 0F, 1F, (quad) ->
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
        MatrixStack stack,
        Supplier<ShaderProgram> shader,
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
    public static void draw(FluidSurface surface, MatrixStack stack, Supplier<ShaderProgram> shader, int overlay,
        int light, Link texture, Color color, boolean sphere, boolean picking, boolean queued)
    {
        try (RenderPassState state = new RenderPassState())
        {
            if (texture == null || BBSModClient.getTextures().getTexture(texture) == null)
            {
                texture = Link.assets("textures/fluid.png");
            }

            BBSModClient.getTextures().bindTexture(texture);
            MinecraftClient.getInstance().gameRenderer.getLightmapTextureManager().enable();
            MinecraftClient.getInstance().gameRenderer.getOverlayTexture().setupOverlayColor();

            ShaderProgram program = shader.get();
            RenderSystem.setShader(() -> program);
            RenderSystem.enableDepthTest();

            if (!queued)
            {
                RenderSystem.depthMask(true);
            }

            if (sphere)
            {
                RenderSystem.enableCull();
            }
            else
            {
                RenderSystem.disableCull();
            }

            if (picking)
            {
                RenderSystem.disableBlend();
            }
            else
            {
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
            }

            float red = FluidParameters.finite(color.r, 1F, 0F, 1F);
            float green = FluidParameters.finite(color.g, 1F, 0F, 1F);
            float blue = FluidParameters.finite(color.b, 1F, 0F, 1F);
            float alpha = FluidParameters.finite(color.a, 1F, 0F, 1F);

            BufferBuilder builder = Tessellator.getInstance().begin(
                VertexFormat.DrawMode.TRIANGLES,
                VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL
            );
            Paint paint = new Paint(stack.peek(), red, green, blue, alpha, sphere || picking, overlay, light);
            GeometryStream stream = FormUtilsClient.getProvider().getStream();
            BoneDeform deform = stream == null ? null : stream.within(stack.peek().getPositionMatrix());

            SheetPicture picture = deform != null && stream.leavesOut() && Holes.areSupportedBy(program) ? pictureOf(surface, deform, stream.pictures()) : null;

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
                deformed(builder, paint, surface.sheet(), deform, sphere, picture);
            }

            BuiltBuffer built = builder.endNullable();

            Holes holes = built == null || picture == null ? null : new Holes(HoleTextures.of(picture.picture()), picture.amounts());

            if (holes != null)
            {
                holes.begin(program, overlay);
            }

            if (built != null)
            {
                BufferRenderer.drawWithGlobalProgram(built);
            }

            if (holes != null)
            {
                holes.finish();
            }
        }
    }
}
