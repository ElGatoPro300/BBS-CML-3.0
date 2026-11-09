package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintLayer;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.system.MemoryUtil;

import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The enchantment glint of the modifiers of a mob over its outline, as the model form gives its glint to the shells: after the body and the outline, the shells are drawn
 * again with the program the glint hands them (the own program of the glint, or the one of the game with a shader pack), in white with the opacity of each layer, over the
 * same geometry, so the glint covers the outline as part of the form. The glint of a layer with Limb scope needs a model to name its limbs and is left out, and so are the
 * flat parts that go through the sheet of the flat pass. The silhouette mask of the body hides the glint where it hides the shells. Render thread only.
 */
final class OutlineMobGlint
{
    private OutlineMobGlint()
    {}

    static void draw(OutlineMobShells.Scope scope)
    {
        if (scope.glint == null || scope.layers.isEmpty())
        {
            return;
        }

        boolean limbed = false;

        for (GlintLayer layer : scope.glint.layers())
        {
            limbed |= !layer.whole();
        }

        if (!limbed)
        {
            run(scope, scope.glint, null, false);

            return;
        }

        /* A layer with Limb scope reaches the bones it names: each bone of the mob gets the layers that reach it (the ones of the whole form and the ones that name it), over the
         * shells of its cuboids only. The Limb scope of the outline narrows it the same way (the layers of a bone are the ones that reach it) */
        Set<String> bones = new LinkedHashSet<>();
        boolean none = false;

        for (OutlineMobCuboid cuboid : scope.cuboids)
        {
            if (cuboid.bone == null)
            {
                none = true;
            }
            else
            {
                bones.add(cuboid.bone);
            }
        }

        if (none)
        {
            run(scope, scope.glint.forLimb(null), null, true);
        }

        for (String bone : bones)
        {
            run(scope, scope.glint.forLimb(LimbTarget.boneId(bone)), bone, true);
        }
    }

    /**
     * Draws a table of glints over the shells.
     *
     * @param restricted whether only the cuboids of {@code bone} are drawn ({@code null}: the ones that are no bone)
     */
    private static void run(OutlineMobShells.Scope scope, GlintTable table, String bone, boolean restricted)
    {
        if (table == null || table.isEmpty())
        {
            return;
        }

        /* The texture the glint is sized for: the first one the layers of the mob were drawn with */
        int modelTexture = scope.textures.values().stream().findFirst().orElse(0);

        Runnable glint = () -> GlintModelPass.render(table, scope.opacity, GlintFamily.ENTITY, null, scope.root, modelTexture, scope.light, (selected, tint, illumination) ->
            shells(scope, selected.get(), tint.r, tint.g, tint.b, illumination, bone, restricted));

        /* A draw replayed from a queue wrote no depth of the shells to be equal to: it tests less or equal */
        Runnable behind = scope.replaying ? () -> GlintModelPass.beforeBody(glint) : glint;

        GlintModelPass.withBodyMask(scope.bodyMask, () -> GlintModelPass.mirroringFormUv(behind));
    }

    private static void shells(OutlineMobShells.Scope scope, ShaderProgram program, float r, float g, float b, int light, String bone, boolean restricted)
    {
        if (program == null)
        {
            return;
        }

        OutlineGlState saved = OutlineGlState.capture();

        /* The shells are seen from inside: the faces that look at the camera are left out */
        RenderSystem.enableCull();

        try
        {
            for (OutlineGeometryLayer layer : scope.layers)
            {
                OutlineGeometryStyle style = layer.style();
                float grow = layer.inflate() / 16F;
                List<OutlineMobCuboid> mine = new ArrayList<>();

                for (OutlineMobCuboid cuboid : scope.cuboidsOf(layer))
                {
                    if (!restricted || Objects.equals(cuboid.bone, bone))
                    {
                        mine.add(cuboid);
                    }
                }

                Map<OutlineMobCuboid, boolean[]> keep = OutlineMobFilters.select(mine, style, grow);
                Map<OutlineMobShells.Scope.Batch, List<OutlineMobCuboid>> groups = new LinkedHashMap<>();

                for (OutlineMobCuboid cuboid : mine)
                {
                    float alpha = scope.opacityOf(cuboid);

                    if (alpha > 0F)
                    {
                        groups.computeIfAbsent(new OutlineMobShells.Scope.Batch(cuboid.uvComplete ? scope.textures.getOrDefault(cuboid.layer, 0) : 0, alpha), (key) -> new ArrayList<>()).add(cuboid);
                    }
                }

                flatSheets(scope, program, layer, r, g, b, light, bone, restricted);

                for (Map.Entry<OutlineMobShells.Scope.Batch, List<OutlineMobCuboid>> group : groups.entrySet())
                {
                    float[] flat = OutlineGeometryPaint.flat(style, group.getKey().alpha());

                    if (flat == null)
                    {
                        continue;
                    }

                    /* The glint limits itself to the opaque texels of the texture the shells of this group were drawn with */
                    RenderSystem.setShaderTexture(1, group.getKey().texture());

                    draw(program, scope.build(group.getValue(), grow, keep, false, true), r, g, b, flat[3], light);
                }
            }
        }
        finally
        {
            saved.restore();
        }
    }

    /* TEMP-DIAG glint-sheet: the size of a texture and the most alpha in it (the coverage the glint reads) */
    static String coverage(int texture)
    {
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);

        int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        ByteBuffer buffer = MemoryUtil.memAlloc(Math.max(4, width * height * 4));

        try
        {
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);

            int most = 0;
            int covered = 0;

            for (int i = 0; i < width * height; i++)
            {
                int alpha = buffer.get(i * 4 + 3) & 255;

                most = Math.max(most, alpha);
                covered += alpha > 25 ? 1 : 0;
            }

            return "size=" + width + "x" + height + " maxAlpha=" + most + " covered=" + covered;
        }
        finally
        {
            MemoryUtil.memFree(buffer);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
        }
    }

    /* TEMP-DIAG glint-sheet: what reaches the sheets of the glint (remove with the other TEMP-DIAG lines) */
    private static long diagTime;

    private static void diag(OutlineMobShells.Scope scope, ShaderProgram program, int layer, String bone, boolean restricted)
    {
        long now = System.currentTimeMillis();

        if (now - diagTime < 2000L)
        {
            return;
        }

        diagTime = now;

        StringBuilder lines = new StringBuilder();

        for (OutlineMobCuboid cuboid : scope.viaField)
        {
            lines.append("\n  flat bone=").append(cuboid.bone).append(" reach=").append(scope.set.reach(cuboid.bone)[layer]).append(" texture=").append(scope.textures.getOrDefault(cuboid.layer, 0)).append(" faces=").append(cuboid.flat.size());
        }

        LoggerFactory.getLogger("BBS/DiagGlint").info("flatSheets layer={} bone={} restricted={} viaField={} program={}{}", layer, bone, restricted, scope.viaField.size(), program.getName(), lines);
    }

    /**
     * The flat parts that the pass of the flat forms outlines (a sheet, not a box): their sheet is drawn with the program of the glint too, its UV reading the silhouette of the part
     * grown by the width, which goes in the slot 1 so the glint stays inside the outline (and inside the texture of the part, where it is opaque).
     */
    private static void flatSheets(OutlineMobShells.Scope scope, ShaderProgram program, OutlineGeometryLayer layer, float r, float g, float b, int light, String bone, boolean restricted)
    {
        int at = scope.layers.indexOf(layer);

        if (at < 0)
        {
            return;
        }

        OutlineGeometryStyle style = layer.style();
        float grow = layer.inflate() / 16F;

        /* TEMP-DIAG glint-sheet */
        diag(scope, program, at, bone, restricted);

        for (OutlineMobCuboid cuboid : scope.viaField)
        {
            float alpha = scope.opacityOf(cuboid);
            OutlineFlatImage image = OutlineFlatImage.of(scope.textures.getOrDefault(cuboid.layer, 0));

            if (alpha <= 0F || image == null || !scope.set.reach(cuboid.bone)[at] || restricted && !Objects.equals(cuboid.bone, bone))
            {
                continue;
            }

            float[] flat = OutlineGeometryPaint.flat(style, alpha);

            if (flat == null)
            {
                continue;
            }

            /* The sheet is seen from both sides */
            RenderSystem.disableCull();

            /* The outline of a flat part is not hidden by the silhouette of the body (its color is not either): a part that stands in front of the body, over it on the screen,
             * keeps its outline and so its glint. The mask is for the shells of the cuboids, whose faces behind the body would show through it */
            GlUniform useMask = program.getUniform("UseBodyMask");

            if (useMask != null)
            {
                useMask.set(0);
            }

            try
            {
                if (scope.geometry.contains(cuboid))
                {
                    /* The sheet is exact geometry: nothing to limit the glint to but the sheet itself (a white texture whose alpha is one) */
                    int white = MinecraftClient.getInstance().getTextureManager().getTexture(OutlineGeometryPaint.WHITE).getGlId();

                    for (OutlineMobCuboid.FlatFace face : cuboid.flat)
                    {
                        Matrix4f matrix = new Matrix4f(cuboid.matrix).mul(face.plane());
                        OutlineMobWalls.Shape shape = OutlineMobWalls.shape(image, face.quadXY(), face.uvXY(), grow, alpha < 0.999F);
                        float uvPerBlock = 16F / Math.max(1, image.width);
                        float[][] mesh = OutlineMobWalls.sheetMesh(matrix, shape.rects(), OutlineMobShells.SLAB, uvPerBlock);
                        int count = mesh[0].length / 3;

                        /* Each layer of the sheet is seen from its inside only, as the color is: with culling on, so the glint shows on both sides without the layers
                         * fighting each other */
                        RenderSystem.enableCull();
                        RenderSystem.setShaderTexture(1, white);
                        draw(program, new OutlineMobShells.Scope.Mesh(mesh[0], mesh[2], mesh[1], new int[count], null, count), r, g, b, flat[3], light);
                        RenderSystem.disableCull();

                        /* The walls along the boundary (the option of the modifier): they are the large faces of the outline, and the glint covers them too */
                        if (style.walls())
                        {
                            float[][] walls = OutlineMobWalls.wallMesh(matrix, shape.segments(), grow, uvPerBlock);
                            int vertices = walls[0].length / 3;

                            draw(program, new OutlineMobShells.Scope.Mesh(walls[0], walls[2], walls[1], new int[vertices], null, vertices), r, g, b, flat[3], light);
                        }
                    }

                    continue;
                }

                for (OutlineMobCuboid.FlatFace face : cuboid.flat)
                {
                    OutlineFlatPass.Sheet sheet = OutlineFlatPass.sheet(new Matrix4f(cuboid.matrix).mul(face.plane()), face.quadXY(), face.uvXY(), image, grow, alpha < 0.999F, false);

                    /* TEMP-DIAG glint-sheet */
                    LoggerFactory.getLogger("BBS/DiagGlint").info("sheet bone={} vertices={} coverageTexture={} {} blend={}/{}/{}/{} depthFunc={} mask={}", cuboid.bone, sheet.count(), sheet.texture(), coverage(sheet.texture()),
                        GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB), GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA), GL11.glGetInteger(GL11.GL_DEPTH_FUNC), scope.bodyMask);

                    RenderSystem.setShaderTexture(1, sheet.texture());
                    draw(program, new OutlineMobShells.Scope.Mesh(sheet.positions(), sheet.uvs(), sheet.normals(), new int[sheet.count()], null, sheet.count()), r, g, b, flat[3], light);
                }
            }
            finally
            {
                RenderSystem.enableCull();

                if (useMask != null)
                {
                    useMask.set(scope.bodyMask != 0 ? 1 : 0);
                }
            }
        }
    }

    /** Draws a mesh with the program of the glint: position and UV when that is its format (the color is the one of the program), the format of the shells otherwise. */
    private static void draw(ShaderProgram program, OutlineMobShells.Scope.Mesh mesh, float r, float g, float b, float a, int light)
    {
        boolean positionOnly = program.getFormat() == VertexFormats.POSITION_TEXTURE;
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, positionOnly ? VertexFormats.POSITION_TEXTURE : VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);

        for (int i = 0; i < mesh.at(); i++)
        {
            if (positionOnly)
            {
                builder.vertex(mesh.drawn()[i * 3], mesh.drawn()[i * 3 + 1], mesh.drawn()[i * 3 + 2]).texture(mesh.uvs()[i * 2], mesh.uvs()[i * 2 + 1]);
            }
            else
            {
                builder.vertex(mesh.drawn()[i * 3], mesh.drawn()[i * 3 + 1], mesh.drawn()[i * 3 + 2])
                    .color(r, g, b, a)
                    .texture(mesh.uvs()[i * 2], mesh.uvs()[i * 2 + 1])
                    .overlay(OverlayTexture.DEFAULT_UV)
                    .light(light)
                    .normal(mesh.normals()[i * 3], mesh.normals()[i * 3 + 1], mesh.normals()[i * 3 + 2]);
            }
        }

        BuiltBuffer built = builder.endNullable();

        if (built == null)
        {
            return;
        }

        RenderSystem.setShader(() -> program);

        if (positionOnly)
        {
            RenderSystem.setShaderColor(r, g, b, a);
        }

        try
        {
            BufferRenderer.drawWithGlobalProgram(built);
        }
        finally
        {
            if (positionOnly)
            {
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            }
        }
    }
}
