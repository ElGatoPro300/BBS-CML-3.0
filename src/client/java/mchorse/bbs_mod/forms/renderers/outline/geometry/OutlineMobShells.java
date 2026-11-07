package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Outline (Geometry) of a mob. A mob is drawn by the vanilla renderer, so there is no model of cubes to build a shell of
 * once: while the mob of a form is drawn, the cuboids that its parts draw are collected with the matrix they are drawn with, and
 * when the form is done the shell of each one is drawn, from the outermost layer to the innermost, in the space of the draw. The
 * armor and anything else vanilla draws with a model part is collected too, so it is outlined with the mob. The shell is made
 * again every frame (a mob has a few cuboids), there is nothing to cache.
 *
 * <p>Limits: only the layers of the Form scope are drawn (the Limb scope is not looked at), the rainbow has no gradient (there is
 * no space of the model to measure it in), the filters and the sides of the Faces mode are not applied or are those of the local
 * space of each cuboid, and a mob that is drawn later (translucent, no shading) is not outlined. Render thread only.</p>
 */
public final class OutlineMobShells
{
    /** The scope that is collecting now, or {@code null}. */
    private static Scope active;

    private OutlineMobShells()
    {}

    /**
     * Begins collecting the cuboids drawn for a form until the scope is closed, when their shells are drawn.
     *
     * @param opacity the opacity the form is drawn with, which the alpha of every style is multiplied by
     */
    public static Scope begin(Form form, boolean picking, float opacity)
    {
        Scope previous = active;

        /* While a scope is inert (picking, the shadow map) nothing is collected, not even for the one around it */
        if (picking || BBSRendering.isIrisShadowPass() || BBSShaders.getOutlineGeometry() == null)
        {
            active = null;

            return new Scope(previous, List.of(), 0F);
        }

        OutlineGeometryTable table = OutlineGeometryModifiers.tableOf(form);
        List<OutlineGeometryLayer> layers = table == null ? List.of() : table.formLayers();

        /* The layers of the form, from the outermost to the innermost: the order they are drawn in */
        Collections.reverse(layers);
        active = layers.isEmpty() ? null : new Scope(previous, layers, opacity);

        return layers.isEmpty() ? new Scope(previous, layers, opacity) : active;
    }

    /** Called when a part of a mob draws one of its cuboids: keeps it, once, for the form that is being drawn. */
    public static void collect(ModelPart.Cuboid cuboid, MatrixStack.Entry entry)
    {
        if (active != null)
        {
            active.add(cuboid, entry.getPositionMatrix());
        }
    }

    public static final class Scope implements AutoCloseable
    {
        private final Scope previous;
        private final List<OutlineGeometryLayer> layers;
        private final float opacity;
        private final List<Collected> cuboids = new ArrayList<>();
        /** A cuboid can be drawn more than once for the same form (the silhouette of a queued draw, a group of bones): it counts once. */
        private final Map<ModelPart.Cuboid, Boolean> seen = new IdentityHashMap<>();

        private Scope(Scope previous, List<OutlineGeometryLayer> layers, float opacity)
        {
            this.previous = previous;
            this.layers = layers;
            this.opacity = opacity;
        }

        private void add(ModelPart.Cuboid cuboid, Matrix4f matrix)
        {
            if (this.seen.put(cuboid, Boolean.TRUE) == null)
            {
                this.cuboids.add(new Collected(new Matrix4f(matrix), cuboid.minX, cuboid.minY, cuboid.minZ, cuboid.maxX, cuboid.maxY, cuboid.maxZ));
            }
        }

        @Override
        public void close()
        {
            active = this.previous;

            if (!this.cuboids.isEmpty() && !this.layers.isEmpty())
            {
                this.draw();
            }
        }

        private void draw()
        {
            /* Under a shader pack: the vanilla program of the pack, with a white texture (see OutlineGeometryRenderer) */
            boolean pack = BBSRendering.useIrisWorldEntityShader(true);
            ShaderProgram program = pack ? GameRenderer.getRenderTypeEntityTranslucentCullProgram() : BBSShaders.getOutlineGeometry();

            if (program == null)
            {
                return;
            }

            int bound = RenderSystem.getShaderTexture(0);

            OutlineGlState saved = OutlineGlState.capture();
            ShaderProgram previousShader = RenderSystem.getShader();

            /* After the body, in one pass: the color and the depth of the rim together, where the body is not in front of it */
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();

            if (pack)
            {
                RenderSystem.setShaderTexture(0, OutlineGeometryPaint.WHITE);
            }

            try
            {
                GlUniform view = program.getUniform("ViewRotationMat");

                if (!pack && view != null)
                {
                    view.set(InverseView.get());
                }

                if (!pack)
                {
                    /* The shell of a mob is not textured yet */
                    OutlineGeometryPaint.noTexture(program);
                    OutlineGeometryPaint.lit(program, false);
                }

                for (OutlineGeometryLayer layer : this.layers)
                {
                    float[] color = pack ? OutlineGeometryPaint.flat(layer.style(), this.opacity) : OutlineGeometryPaint.apply(program, layer.style(), this.opacity, null, null);

                    if (color != null)
                    {
                        this.drawLayer(program, layer.inflate() / 16F, color);
                    }
                }
            }
            finally
            {
                if (pack)
                {
                    RenderSystem.setShaderTexture(0, bound);
                }

                saved.restore();

                if (previousShader != null)
                {
                    RenderSystem.setShader(() -> previousShader);
                }
            }
        }

        private void drawLayer(ShaderProgram program, float grow, float[] color)
        {
            BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            Vector3f position = new Vector3f();

            for (Collected cuboid : this.cuboids)
            {
                float[][] bounds = {
                    {cuboid.minX / 16F - grow, cuboid.minY / 16F - grow, cuboid.minZ / 16F - grow},
                    {cuboid.maxX / 16F + grow, cuboid.maxY / 16F + grow, cuboid.maxZ / 16F + grow}
                };

                /* A mirrored matrix turns the winding the other way: the shell turns with it */
                boolean mirrored = cuboid.matrix.determinant() < 0F;

                for (int face = 0; face < OutlineShellBuilder.NORMALS.length; face++)
                {
                    for (int i = 0; i < OutlineShellBuilder.TRIANGLES.length; i++)
                    {
                        int[] pick = OutlineShellBuilder.CORNERS[face][OutlineShellBuilder.TRIANGLES[mirrored ? OutlineShellBuilder.TRIANGLES.length - 1 - i : i]];

                        position.set(bounds[pick[0]][0], bounds[pick[1]][1], bounds[pick[2]][2]);
                        cuboid.matrix.transformPosition(position);

                        builder.vertex(position.x, position.y, position.z)
                            .color(color[0], color[1], color[2], color[3])
                            .texture(2F * face, 0F)
                            .overlay(OverlayTexture.DEFAULT_UV)
                            .light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
                            .normal(0F, 1F, 0F);
                    }
                }
            }

            BuiltBuffer built = builder.endNullable();

            if (built != null)
            {
                RenderSystem.setShader(() -> program);
                BufferRenderer.drawWithGlobalProgram(built);
            }
        }
    }

    /** A cuboid with the matrix of the part that drew it, and its bounds in the units of the model (sixteenths of a block). */
    private record Collected(Matrix4f matrix, float minX, float minY, float minZ, float maxX, float maxY, float maxZ)
    {}
}
