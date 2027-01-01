package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.client.rendering.holes.PlacedFormats;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.utils.FlatMesh;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintLayer;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferBuilder.RenderedBuffer;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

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

        Runnable mirrored = () -> GlintModelPass.mirroringFormUv(behind);

        /* Drawn into a framebuffer (the forms inside a framebuffer form) the plane of the Form mapping is taken from the face and not from the normals of the vertices: under NeoForge the pattern came out stretched on the
         * walls of the shells with them */
        Runnable planes = BBSRendering.isRenderingOffscreen() ? () -> GlintModelPass.withDerivedNormals(mirrored) : mirrored;

        planes.run();
    }

    private static void shells(OutlineMobShells.Scope scope, ShaderInstance program, float r, float g, float b, int light, String bone, boolean restricted)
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

                /* The body cuts the glint as it cuts the color of the layer */
                try (OutlineCut.Scope cut = scope.cutOf(style).open(program, 1))
                {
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
        }
        finally
        {
            saved.restore();
        }
    }

    /**
     * The flat parts that the pass of the flat forms outlines (a sheet, not a box): their sheet is drawn with the program of the glint too, its UV reading the silhouette of the part
     * grown by the width, which goes in the slot 1 so the glint stays inside the outline (and inside the texture of the part, where it is opaque).
     */
    private static void flatSheets(OutlineMobShells.Scope scope, ShaderInstance program, OutlineGeometryLayer layer, float r, float g, float b, int light, String bone, boolean restricted)
    {
        int at = scope.layers.indexOf(layer);

        if (at < 0)
        {
            return;
        }

        OutlineGeometryStyle style = layer.style();
        float grow = layer.inflate() / 16F;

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

            try
            {
                if (scope.geometry.contains(cuboid))
                {
                    /* The sheet is exact geometry: nothing to limit the glint to but the sheet itself (a white texture whose alpha is one) */
                    int white = Minecraft.getInstance().getTextureManager().getTexture(OutlineGeometryPaint.WHITE).getId();

                    for (OutlineMobCuboid.FlatFace face : cuboid.flat)
                    {
                        Matrix4f matrix = cuboid.flatMatrix(face);
                        FlatMesh surface = cuboid.surface(face);
                        OutlineMobWalls.Shape shape = OutlineMobWalls.shape(image, surface, grow, OutlineMobWalls.isRing(surface, alpha));
                        float uvPerBlock = 16F / Math.max(1, image.width);
                        OutlineMobShells.Scope.Mesh mesh = OutlineMobWalls.sheetMesh(matrix, surface.sheet(), shape.rects(), OutlineMobShells.SLAB, uvPerBlock);

                        /* Each layer of the sheet is seen from its inside only, as the color is: with culling on, so the glint shows on both sides without the layers
                         * fighting each other */
                        RenderSystem.enableCull();
                        RenderSystem.setShaderTexture(1, white);
                        draw(program, mesh, r, g, b, flat[3], light);
                        RenderSystem.disableCull();

                        /* The walls along the boundary (the option of the modifier): they are the large faces of the outline, and the glint covers them too */
                        if (style.walls())
                        {
                            draw(program, OutlineMobWalls.wallMesh(matrix, surface.sheet(), shape.segments(), surface.growZ(grow), uvPerBlock), r, g, b, flat[3], light);
                        }
                    }

                    continue;
                }
            }
            finally
            {
                RenderSystem.enableCull();
            }
        }
    }

    /** Draws a mesh with the program of the glint: position and UV when that is its format (the color is the one of the program), the format of the shells otherwise. */
    static void draw(ShaderInstance program, OutlineMobShells.Scope.Mesh mesh, float r, float g, float b, float a, int light)
    {
        boolean positionOnly = program.getVertexFormat() == DefaultVertexFormat.POSITION_TEX;
        ShellHoles holes = Holes.areSupportedBy(program) ? mesh.holes() : null;
        VertexFormat position = holes == null ? DefaultVertexFormat.POSITION_TEX : PlacedFormats.of(DefaultVertexFormat.POSITION_TEX);
        BufferBuilder builder = Tesselator.getInstance().getBuilder();

        builder.begin(VertexFormat.Mode.TRIANGLES, positionOnly ? position : DefaultVertexFormat.NEW_ENTITY);

        for (int i = 0; i < mesh.at(); i++)
        {
            if (positionOnly)
            {
                builder.vertex(mesh.drawn()[i * 3], mesh.drawn()[i * 3 + 1], mesh.drawn()[i * 3 + 2]).uv(mesh.uvs()[i * 2], mesh.uvs()[i * 2 + 1]).overlayCoords(ShellHoles.overlayOf(holes, i)).endVertex();
            }
            else
            {
                builder.vertex(mesh.drawn()[i * 3], mesh.drawn()[i * 3 + 1], mesh.drawn()[i * 3 + 2])
                    .color(r, g, b, a)
                    .uv(mesh.uvs()[i * 2], mesh.uvs()[i * 2 + 1])
                    .overlayCoords(ShellHoles.overlayOf(holes, i))
                    .uv2(light)
                    .normal(mesh.normals()[i * 3], mesh.normals()[i * 3 + 1], mesh.normals()[i * 3 + 2])
                    .endVertex();
            }
        }

        RenderedBuffer built = builder.endOrDiscardIfEmpty();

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
            /* A framebuffer form being filled: the effect programs write (or darken) its second attachment and keep the alpha of the buffer (see FramebufferEmission) */
            FramebufferEmission.onProgram(program);
            ShellHoles.during(holes, program, () -> BufferUploader.drawWithShader(built));
            FramebufferEmission.afterDraw();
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
