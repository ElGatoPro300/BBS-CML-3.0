package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.PackBodyMask;
import mchorse.bbs_mod.effects.color.render.PackEmission;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryColorMode;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineTextureMode;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Layer, flat-geometry, and mask drawing routines for {@link OutlineMobShells}.
 */
final class OutlineMobLayersDraw
{
    static void drawMask(OutlineMobShells.Scope scope, ModelOutlineRenderer contour, OutlineGeometryLayer layer)
    {
        Map<Integer, List<OutlineMobCuboid>> groups = new LinkedHashMap<>();
        List<OutlineMobCuboid> mine = scope.cuboidsOf(layer);

        for (OutlineMobCuboid cuboid : mine)
        {
            if (scope.opacityOf(cuboid) > 0F)
            {
                groups.computeIfAbsent(cuboid.uvComplete ? scope.textures.getOrDefault(cuboid.layer, 0) : 0, (key) -> new ArrayList<>()).add(cuboid);
            }
        }

        List<OutlineMobCuboid> flats = scope.flatOf(layer);
        Map<OutlineMobCuboid, boolean[]> keep = OutlineMobFilters.select(mine, layer.style(), layer.inflate() / 16F);

        if (groups.isEmpty() && flats.isEmpty())
        {
            return;
        }

        int bound = RenderSystem.getShaderTexture(0);
        int white = MinecraftClient.getInstance().getTextureManager().getTexture(OutlineGeometryPaint.WHITE).getGlId();
        boolean culling = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        RenderSystem.enableCull();

        try
        {
            for (Map.Entry<Integer, List<OutlineMobCuboid>> group : groups.entrySet())
            {
                OutlineMobShells.Scope.Mesh mesh = scope.build(group.getValue(), layer.inflate() / 16F, keep, false, true);

                RenderSystem.setShaderTexture(0, group.getKey() > 0 ? group.getKey() : white);

                BuiltBuffer buffer = OutlineMobMesh.maskBuffer(mesh);

                if (buffer != null)
                {
                    try
                    {
                        contour.drawIntoMask(buffer);
                    }
                    finally
                    {
                        buffer.release();
                    }
                }
            }

            RenderSystem.disableCull();
            drawFlatMask(scope, contour, flats, layer.inflate() / 16F);
        }
        finally
        {
            if (culling)
            {
                RenderSystem.enableCull();
            }
            else
            {
                RenderSystem.disableCull();
            }

            RenderSystem.setShaderTexture(0, bound);
        }
    }

    static List<OutlineMobMask.Part> maskParts(OutlineMobShells.Scope scope)
    {
        Map<Integer, List<OutlineMobCuboid>> groups = new LinkedHashMap<>();
        List<OutlineMobMask.Part> parts = new ArrayList<>();

        for (OutlineMobCuboid cuboid : scope.cuboids)
        {
            if (scope.opacityOf(cuboid) <= 0F)
            {
                continue;
            }

            int texture = scope.textures.getOrDefault(cuboid.layer, 0);

            if (!cuboid.flat.isEmpty() && texture > 0)
            {
                for (OutlineMobCuboid.FlatFace face : cuboid.flat)
                {
                    parts.add(flatMask(cuboid, face, texture));
                }

                continue;
            }

            groups.computeIfAbsent(cuboid.uvComplete ? texture : 0, (key) -> new ArrayList<>()).add(cuboid);
        }

        for (Map.Entry<Integer, List<OutlineMobCuboid>> group : groups.entrySet())
        {
            OutlineMobShells.Scope.Mesh faces = scope.build(group.getValue(), 0F, new IdentityHashMap<>(), false, true);

            parts.add(new OutlineMobMask.Part(group.getKey(), faces.drawn(), faces.uvs(), faces.faceOf(), faces.at()));
        }

        return parts;
    }

    static void drawFlat(OutlineMobShells.Scope scope)
    {
        for (OutlineMobCuboid cuboid : scope.viaField)
        {
            float alpha = scope.opacityOf(cuboid);
            OutlineFlatImage image = OutlineFlatImage.of(scope.textures.getOrDefault(cuboid.layer, 0));

            if (alpha <= 0F || image == null)
            {
                continue;
            }

            boolean[] reach = scope.set.reach(cuboid.bone);
            List<OutlineGeometryLayer> mine = new ArrayList<>();

            for (int i = 0; i < reach.length; i++)
            {
                if (reach[i])
                {
                    mine.add(scope.layers.get(i));
                }
            }

            ColorPassPlan steps = OutlineMobEffects.stepsOf(scope.plan, scope.mobBounds, cuboid.bone);
            ShaderProgram flatProgram = OutlineAfterComposite.usesPackProgram() ? GameRenderer.getRenderTypeEntityTranslucentCullProgram() : BBSShaders.getOutlineGeometry();

            try (OutlineMobEffects.Scope effects = OutlineMobEffects.open(flatProgram, steps, scope.mobBounds, scope.root))
            {
                drawGeometry(scope, cuboid, image, mine, alpha);
            }
        }
    }

    static void drawLayer(OutlineMobShells.Scope scope, ShaderProgram program, float grow, float[] color, OutlineGeometryLayer layer)
    {
        Map<OutlineMobShells.Scope.Batch, List<OutlineMobCuboid>> groups = new LinkedHashMap<>();
        List<OutlineMobCuboid> mine = scope.cuboidsOf(layer);

        if (mine.isEmpty())
        {
            return;
        }

        for (OutlineMobCuboid cuboid : mine)
        {
            float alpha = scope.opacityOf(cuboid);

            if (alpha > 0F)
            {
                ColorPassPlan steps = OutlineMobEffects.stepsOf(scope.plan, scope.mobBounds, cuboid.bone);

                groups.computeIfAbsent(new OutlineMobShells.Scope.Batch(cuboid.uvComplete ? scope.textures.getOrDefault(cuboid.layer, 0) : 0, alpha, steps), (key) -> new ArrayList<>()).add(cuboid);
            }
        }

        boolean pack = OutlineAfterComposite.usesPackProgram();
        int white = RenderSystem.getShaderTexture(0);
        Map<OutlineMobCuboid, boolean[]> keep = OutlineMobFilters.select(mine, layer.style(), grow);
        OutlineGeometryStyle style = layer.style();

        if (!pack)
        {
            OutlineGeometryPaint.lit(program, !style.luminous());
        }

        float emission = pack ? OutlineGeometryRenderer.emissionOf(style, scope.opacity) : 0F;
        boolean boosted = emission > 0F && PackEmission.supports(program);

        if (boosted)
        {
            color = new float[] {color[0] * (style.glowTint() >> 16 & 255) / 255F, color[1] * (style.glowTint() >> 8 & 255) / 255F, color[2] * (style.glowTint() & 255) / 255F, color[3]};
        }

        if (!pack && scope.bodyMask != 0)
        {
            OutlineGeometryPaint.mask(program, true);
            RenderSystem.setShaderTexture(3, scope.bodyMask);
        }

        try (PackEmission boost = boosted ? new PackEmission(program, emission) : null;
             PackBodyMask hidden = pack && scope.bodyMask != 0 && PackBodyMask.supports(program) ? new PackBodyMask(program, scope.bodyMask) : null)
        {
            for (Map.Entry<OutlineMobShells.Scope.Batch, List<OutlineMobCuboid>> group : groups.entrySet())
            {
                try (OutlineMobEffects.Scope effects = OutlineMobEffects.open(program, group.getKey().steps(), scope.mobBounds, scope.root))
                {
                    drawGroup(scope, program, pack, grow, color, layer, group.getValue(), imageOf(style, group.getKey().texture()), white, keep, group.getKey().alpha());
                }
            }
        }
        finally
        {
            RenderSystem.setShaderTexture(0, white);

            if (!pack)
            {
                OutlineGeometryPaint.noTexture(program);
                OutlineGeometryPaint.lit(program, false);
                OutlineGeometryPaint.mask(program, false);
            }
        }
    }

    private static void drawFlatMask(OutlineMobShells.Scope scope, ModelOutlineRenderer contour, List<OutlineMobCuboid> flats, float grow)
    {
        for (OutlineMobCuboid cuboid : flats)
        {
            OutlineFlatImage image = scope.opacityOf(cuboid) > 0F ? OutlineFlatImage.of(scope.textures.getOrDefault(cuboid.layer, 0)) : null;

            if (image == null)
            {
                continue;
            }

            for (OutlineMobCuboid.FlatFace face : cuboid.flat)
            {
                OutlineFlatPass.Prepared prepared = OutlineFlatPass.prepare(null, true, false, true, null, face.quadXY(), face.uvXY(), image, true, grow, 1, false, null);

                BuiltBuffer buffer = OutlineFlatPass.buffer(scope.root, new Matrix4f(cuboid.matrix).mul(face.plane()), prepared.mesh(), null, new float[] {1F, 1F, 1F, 1F}, 0, true);

                if (buffer != null)
                {
                    try
                    {
                        contour.drawIntoMask(buffer);
                    }
                    finally
                    {
                        buffer.release();
                    }
                }
            }
        }
    }

    private static OutlineMobMask.Part flatMask(OutlineMobCuboid cuboid, OutlineMobCuboid.FlatFace face, int texture)
    {
        Matrix4f matrix = new Matrix4f(cuboid.matrix).mul(face.plane());
        float[] quad = face.quadXY();
        int[] order = {0, 2, 1, 1, 2, 3};
        float[] drawn = new float[order.length * 3];
        float[] uvs = new float[order.length * 2];
        Vector3f position = new Vector3f();

        for (int i = 0; i < order.length; i++)
        {
            matrix.transformPosition(position.set(quad[order[i] * 2], quad[order[i] * 2 + 1], 0F));
            drawn[i * 3] = position.x;
            drawn[i * 3 + 1] = position.y;
            drawn[i * 3 + 2] = position.z;
            uvs[i * 2] = face.uvXY()[order[i] * 2];
            uvs[i * 2 + 1] = face.uvXY()[order[i] * 2 + 1];
        }

        return new OutlineMobMask.Part(texture, drawn, uvs, new int[order.length], order.length);
    }

    private static void drawGeometry(OutlineMobShells.Scope scope, OutlineMobCuboid cuboid, OutlineFlatImage image, List<OutlineGeometryLayer> mine, float alpha)
    {
        boolean pack = OutlineAfterComposite.usesPackProgram();
        boolean hollow = alpha < 0.999F;

        OutlineImmediateLayers.run(mine, alpha, !scope.replaying, scope.space, (program, grow, color, layer) ->
        {
            OutlineGeometryStyle style = layer.style();
            boolean masked = scope.bodyMask != 0;
            Runnable remask = () ->
            {
                if (!pack && masked)
                {
                    OutlineGeometryPaint.mask(program, true);
                    RenderSystem.setShaderTexture(3, scope.bodyMask);
                }
            };

            if (!pack)
            {
                OutlineGeometryPaint.noTexture(program);
                OutlineGeometryPaint.lit(program, !style.luminous());
                remask.run();
            }

            try
            {
                boolean faces = style.mode() == OutlineGeometryColorMode.FACES;
                float[] sideColors = faces && pack ? OutlineGeometryPaint.sides(style, alpha, false) : null;

                if (faces && pack && sideColors == null)
                {
                    return;
                }

                float emission = pack ? OutlineGeometryRenderer.emissionOf(style, alpha) : 0F;
                boolean boosted = emission > 0F && PackEmission.supports(program);
                float[] tinted = !boosted ? color : new float[] {color[0] * (style.glowTint() >> 16 & 255) / 255F, color[1] * (style.glowTint() >> 8 & 255) / 255F, color[2] * (style.glowTint() & 255) / 255F, color[3]};
                boolean textured = style.textureMode() != OutlineTextureMode.REPLACE;
                int bound = RenderSystem.getShaderTexture(0);
                OutlineGradient spread = pack ? style.asGradient(OutlineGeometryPaint.clock(style)) : null;
                boolean gradient = spread != null && spread.isVisible() && sideColors == null && !textured;

                try (PackEmission boost = boosted ? new PackEmission(program, emission) : null;
                     PackBodyMask hidden = pack && masked && PackBodyMask.supports(program) ? new PackBodyMask(program, scope.bodyMask) : null)
                {
                    for (OutlineMobCuboid.FlatFace face : cuboid.flat)
                    {
                        OutlineMobWalls.Shape shape = OutlineMobWalls.shape(image, face.quadXY(), face.uvXY(), grow, hollow);
                        Matrix4f matrix = new Matrix4f(cuboid.matrix).mul(face.plane());
                        float[] sheetColor = tinted;
                        float[] wallColor = tinted;
                        OutlineMobWalls.Uv along = null;

                        if (gradient)
                        {
                            Vector4f row = OutlineGradientPaint.row(spread, scope.bounds(grow), new Matrix4f(scope.toForm).mul(matrix));

                            along = OutlineMobWalls.along(row);
                            sheetColor = new float[] {1F, 1F, 1F, color[3]};
                            wallColor = sheetColor;
                            RenderSystem.setShaderTexture(0, OutlineGradientTexture.of(spread));
                        }

                        OutlineFlatField.Result field = textured ? OutlineFlatPass.silhouetteOf(image, face.quadXY(), face.uvXY(), grow, true, true, hollow) : null;
                        OutlineMobWalls.Uv uv = field == null ? null : OutlineMobWalls.uvOf(face.quadXY(), face.uvXY(), field);

                        if (uv != null)
                        {
                            RenderSystem.setShaderTexture(0, field.texture());

                            if (!pack)
                            {
                                OutlineGeometryPaint.silhouette(program, style);
                                remask.run();
                            }
                            else
                            {
                                float[] own = OutlineGeometryPaint.flat(style, alpha, true);

                                if (own == null)
                                {
                                    continue;
                                }

                                sheetColor = boosted ? new float[] {own[0] * (style.glowTint() >> 16 & 255) / 255F, own[1] * (style.glowTint() >> 8 & 255) / 255F, own[2] * (style.glowTint() & 255) / 255F, own[3]} : own;
                            }
                        }

                        OutlineMobWalls.drawSheet(program, matrix, scope.toForm, shape.rects(), OutlineMobShells.SLAB, sheetColor, scope.light, style.luminous(), faces, sideColors, uv != null ? uv : along);

                        if (uv != null)
                        {
                            RenderSystem.setShaderTexture(0, bound);

                            if (!pack)
                            {
                                OutlineGeometryPaint.noTexture(program);
                                remask.run();
                            }
                        }

                        if (style.walls())
                        {
                            OutlineMobWalls.draw(program, matrix, scope.toForm, shape.segments(), grow, wallColor, scope.light, style.luminous(), faces, sideColors, along);
                        }

                        if (along != null)
                        {
                            RenderSystem.setShaderTexture(0, bound);
                        }
                    }
                }
            }
            finally
            {
                if (!pack)
                {
                    OutlineGeometryPaint.lit(program, false);

                    if (masked)
                    {
                        OutlineGeometryPaint.mask(program, false);
                    }
                }
            }
        });
    }

    private static void drawGroup(OutlineMobShells.Scope scope, ShaderProgram program, boolean pack, float grow, float[] color, OutlineGeometryLayer layer, List<OutlineMobCuboid> cuboids, int image, int white, Map<OutlineMobCuboid, boolean[]> keep, float alpha)
    {
        OutlineGeometryStyle style = layer.style();

        if (scope.opacity > 0F && alpha != scope.opacity)
        {
            color = new float[] {color[0], color[1], color[2], color[3] * alpha / scope.opacity};
        }

        boolean textured = image > 0 && style.textureMode() != OutlineTextureMode.REPLACE;

        if (!pack)
        {
            OutlineGeometryPaint.texture(program, style, image > 0, false);
            RenderSystem.setShaderTexture(0, image > 0 ? image : white);
        }
        else if (textured)
        {
            RenderSystem.setShaderTexture(0, image);
            color = OutlineGeometryPaint.flat(style, alpha, true);

            if (color == null)
            {
                return;
            }
        }

        float[] sideColors = pack && style.mode() == OutlineGeometryColorMode.FACES ? OutlineGeometryPaint.sides(style, alpha, textured) : null;

        if (pack && style.mode() == OutlineGeometryColorMode.FACES && sideColors == null)
        {
            return;
        }

        OutlineGradient spread = pack ? style.asGradient(OutlineGeometryPaint.clock(style)) : null;
        OutlineTextureMode mode = style.textureMode();
        boolean gradient = spread != null && spread.isVisible() && !(textured && mode == OutlineTextureMode.TEXTURE);
        boolean twoPass = pack && textured && (mode == OutlineTextureMode.ADD || mode == OutlineTextureMode.SCREEN || mode == OutlineTextureMode.MIX || (mode == OutlineTextureMode.MULTIPLY && gradient));
        boolean luminous = style.luminous();
        OutlineMobShells.Scope.Mesh mesh = scope.build(cuboids, grow, keep, gradient, luminous);
        int light = luminous ? LightmapTextureManager.MAX_LIGHT_COORDINATE : scope.light;

        byte[] colors = null;
        float[] gradientUv = null;

        if (sideColors != null)
        {
            colors = new byte[mesh.at() * 4];

            for (int i = 0; i < mesh.at(); i++)
            {
                for (int channel = 0; channel < 4; channel++)
                {
                    colors[i * 4 + channel] = (byte) OutlineMobMesh.channel(sideColors[mesh.faceOf()[i] * 4 + channel]);
                }
            }
        }
        else if (gradient)
        {
            Vector4f row = OutlineGradientPaint.row(spread, scope.bounds(grow), new Matrix4f());
            OutlineGradientPaint.Vertices paint = new OutlineGradientPaint.Vertices(spread, row, alpha, 1F, 1F, 1F, false, true);

            gradientUv = OutlineGradientPaint.vertexUv(paint, mesh.inForm());
        }

        if (twoPass)
        {
            OutlineMobMesh.drawTwoPass(program, style, image, white, mesh.drawn(), mesh.uvs(), gradientUv, spread, mesh.faceOf(), mesh.at(), colors, color, mesh.normals(), light, alpha);

            return;
        }

        if (gradientUv != null)
        {
            System.arraycopy(gradientUv, 0, mesh.uvs(), 0, mesh.at() * 2);
            RenderSystem.setShaderTexture(0, OutlineGradientTexture.of(spread));
            color = new float[] {1F, 1F, 1F, alpha};
        }

        OutlineMobMesh.submit(program, pack, mesh.drawn(), mesh.uvs(), mesh.faceOf(), mesh.at(), colors, color, mesh.normals(), light);
    }

    private static int imageOf(OutlineGeometryStyle style, int groupTexture)
    {
        if (style.texture() != null)
        {
            Texture named = BBSModClient.getTextures().getTexture(style.texture());

            return named == null ? 0 : named.id;
        }

        return groupTexture;
    }

    static void captureContours(OutlineMobShells.Scope scope)
    {
        if (!ModelOutlineRenderer.get().isActive() || BBSRendering.isIrisShadowPass())
        {
            return;
        }

        scope.eachGroup(() ->
        {
            scope.bodyMask = scope.renderMask();
            scope.findFieldCuboids();

            try
            {
                captureContour(scope);
            }
            finally
            {
                if (scope.bodyMask != 0)
                {
                    RenderSystem.setShaderTexture(3, 0);
                }

                scope.bodyMask = 0;
            }
        });
    }

    private static void captureContour(OutlineMobShells.Scope scope)
    {
        ModelOutlineRenderer contour = ModelOutlineRenderer.get();

        if (scope.membership == null || !contour.isActive() || BBSRendering.isIrisShadowPass())
        {
            return;
        }

        OutlineGeometryLayer outermost = null;

        for (OutlineGeometryLayer layer : scope.layers)
        {
            if (outermost == null || layer.inflate() > outermost.inflate())
            {
                outermost = layer;
            }
        }

        if (outermost == null || outermost.inflate() <= 0F)
        {
            return;
        }

        OutlineGeometryLayer layer = outermost;
        int silhouette = scope.bodyMask;

        contour.captureShellGroup(scope.membership, () -> contour.withBodyMask(silhouette, () -> drawMask(scope, contour, layer)));
    }

    private OutlineMobLayersDraw()
    {}
}
