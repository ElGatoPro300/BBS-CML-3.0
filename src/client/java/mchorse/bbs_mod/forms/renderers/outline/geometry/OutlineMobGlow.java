package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.FlatQuadGlow;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.PackBodyMask;
import mchorse.bbs_mod.effects.color.render.PackEmission;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.utils.FlatMesh;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.LightmapTextureManager;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Glow and luminous effect redraw passes for {@link OutlineMobShells}.
 */
final class OutlineMobGlow
{
    static void glow(OutlineMobShells.Scope scope)
    {
        boolean pack = OutlineAfterComposite.usesPackProgram();
        boolean emitted = pack && PackEmission.supports(BBSShaders.program(ShaderProgramKeys.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL));
        Set<List<Object>> keys = new LinkedHashSet<>();
        Set<List<Object>> luminous = new LinkedHashSet<>();

        for (OutlineGeometryLayer layer : scope.layers)
        {
            OutlineGeometryStyle style = layer.style();

            if (style.glow() != 0F && layer.inflate() > 0F)
            {
                keys.add(List.of(style.glow(), style.glowRadius(), style.glowTint(), false));
            }

            /* Inside a framebuffer form with a second attachment a luminous outline emits as a glow of its base intensity, with no halo; first, so a negative glow darkens it after */
            if (FramebufferEmission.filling() && style.luminous() && !OutlineGeometryPaint.varies(style, false) && layer.inflate() > 0F)
            {
                luminous.add(List.of(1F, 0F, style.glowTint(), true));
            }
        }

        if (keys.isEmpty() && luminous.isEmpty())
        {
            return;
        }

        luminous.addAll(keys);
        keys = luminous;

        OutlineGlState saved = OutlineGlState.capture();

        try
        {
            RenderSystem.enableCull();

            for (List<Object> key : keys)
            {
                float intensity = (Float) key.get(0);
                float radius = (Float) key.get(1);
                int tint = (Integer) key.get(2);
                boolean base = (Boolean) key.get(3);
                ColorPassPlan.Step step = new ColorPassPlan.Step(ColorPassPlan.Kind.GLOW, 1F, 1F, 1F, intensity, radius, ColorPassPlan.TintMode.MULTIPLY, List.of());
                Supplier<ShaderProgram> program = pack ? BBSShaders.vanilla(ShaderProgramKeys.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL) : VanillaFormColorPass.PLAIN;

                FramebufferEmission.emissionOnly(base);
                try
                {
                    ModelSurfaceColorPass.renderAddedPasses(ColorPassPlan.of(step), scope.bounds(0F), scope.root, program, new Color().set(1F, 1F, 1F, scope.opacity), (selected, shade, light) ->
                    {
                        if ((emitted || scope.faintReplay) && intensity > 0F && !FlatQuadGlow.isCapturing())
                        {
                            return;
                        }

                        ShaderProgram shader = selected.get() == null ? BBSShaders.getOutlineGeometry() : selected.get();

                        for (OutlineGeometryLayer layer : scope.layers)
                        {
                            OutlineGeometryStyle style = layer.style();

                            if (base ? style.glowTint() == tint : style.glow() == intensity && style.glowRadius() == radius && style.glowTint() == tint)
                            {
                                OutlineGeometryPaint.layer(style, () -> glowLayer(scope, shader, style, layer.inflate() / 16F, shade, scope.cuboidsOf(layer), scope.flatOf(layer), false));
                            }
                        }
                    });
                }
                finally
                {
                    FramebufferEmission.emissionOnly(false);
                }
            }
        }
        finally
        {
            saved.restore();
        }
    }

    static void redraws(OutlineMobShells.Scope scope)
    {
        boolean pack = OutlineAfterComposite.usesPackProgram();
        Supplier<ShaderProgram> program = pack ? BBSShaders.vanilla(ShaderProgramKeys.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL) : VanillaFormColorPass.PLAIN;
        OutlineGlState saved = null;

        for (ColorPassPlan.Step step : scope.plan.steps())
        {
            boolean glow = step.kind() == ColorPassPlan.Kind.GLOW && !(step.d() > 0F && step.masks().isEmpty() && step.limbs().isEmpty());

            if (!glow && step.kind() != ColorPassPlan.Kind.LUMINOUS)
            {
                continue;
            }

            saved = saved == null ? OutlineGlState.capture() : saved;

            RenderSystem.enableCull();
            ModelSurfaceColorPass.renderAddedPasses(ColorPassPlan.of(step), scope.mobBounds, scope.root, program, new Color().set(1F, 1F, 1F, scope.opacity), (selected, shade, light) ->
            {
                ShaderProgram shader = selected.get();

                if (shader == null)
                {
                    return;
                }

                for (OutlineGeometryLayer layer : scope.layers)
                {
                    List<OutlineMobCuboid> reached = reachedBy(scope.cuboidsOf(layer), step);
                    List<OutlineMobCuboid> flat = reachedBy(scope.flatOf(layer), step);

                    if (!reached.isEmpty() || !flat.isEmpty())
                    {
                        OutlineGeometryPaint.layer(layer.style(), () -> glowLayer(scope, shader, layer.style(), layer.inflate() / 16F, shade, reached, flat, true));
                    }
                }
            });
        }

        if (saved != null)
        {
            saved.restore();
        }
    }

    private static void glowLayer(OutlineMobShells.Scope scope, ShaderProgram program, OutlineGeometryStyle style, float grow, Color shade, List<OutlineMobCuboid> mine, List<OutlineMobCuboid> flat, boolean effect)
    {
        float[] base = OutlineGeometryPaint.flat(style, scope.opacity);

        if (base == null)
        {
            return;
        }

        OutlineMobShells.Scope.Mesh mesh = scope.build(mine, grow, OutlineMobFilters.select(mine, style, grow), false, true);
        float tr = effect ? 1F : (style.glowTint() >> 16 & 255) / 255F;
        float tg = effect ? 1F : (style.glowTint() >> 8 & 255) / 255F;
        float tb = effect ? 1F : (style.glowTint() & 255) / 255F;
        int white = RenderSystem.getShaderTexture(0);

        RenderSystem.setShaderTexture(0, OutlineGeometryPaint.WHITE);

        boolean capture = FlatQuadGlow.isCapturing();
        boolean pack = OutlineAfterComposite.usesPackProgram();
        /* A glow inside a framebuffer form filled with its second attachment: the program of the effect (it writes that attachment) and not the program of the outline */
        boolean emitting = !effect && !capture && FramebufferEmission.filling() && (program == BBSShaders.getSurfaceEmission(false) || program == BBSShaders.getSurfaceEmission(true));
        ShaderProgram own = effect || emitting ? null : capture ? BBSShaders.getOutlineGeometryCapture() : pack ? null : BBSShaders.getOutlineGeometry();
        boolean viaUniform = own != null || effect && !pack;

        if (own != null)
        {
            program = own;

            GlUniform view = program.getUniform("ViewRotationMat");

            if (view != null)
            {
                view.set(InverseView.get());
            }

            OutlineGeometryPaint.plain(program);
            OutlineGeometryPaint.noTexture(program);
            OutlineGeometryPaint.lit(program, false);
            OutlineGeometryPaint.capture(program, capture);
        }

        float factor = FlatQuadGlow.factor(shade);
        boolean single = capture || emitting && program == BBSShaders.getSurfaceEmission(false);
        /* Inside a framebuffer form the glow is one pass with the whole brightness in the color of the program: the second attachment blends with "over", so the passes that add up in the world would replace each other */
        int passes = single ? 1 : FlatQuadGlow.passes(factor);
        float modulator = FlatQuadGlow.modulator(single, false, factor);
        ShaderProgram used = program;

        if (modulator > 1F)
        {
            RenderSystem.setShaderColor(modulator, modulator, modulator, 1F);
        }

        OutlineCut cut = scope.cutOf(style);

        if (viaUniform)
        {
            cut.apply(used);
        }

        /* A framebuffer form being filled: a darkening must not lower the alpha of the buffer (see FramebufferEmission) */
        FramebufferEmission.onProgram(used);

        try (PackBodyMask hidden = own == null ? cut.pack(used, 0) : null)
        {
            for (int pass = 0; pass < passes; pass++)
            {
                Color weighted = single ? FlatQuadGlow.scaled(shade, factor) : FlatQuadGlow.pass(shade, factor, pass);
                float[] color = {base[0] * tr * weighted.r, base[1] * tg * weighted.g, base[2] * tb * weighted.b, base[3]};

                OutlineMobMesh.submit(used, true, mesh.drawn(), mesh.uvs(), mesh.faceOf(), mesh.at(), null, color, mesh.normals(), LightmapTextureManager.MAX_LIGHT_COORDINATE, mesh.holes());
                glowFlat(scope, used, style, grow, flat, color);
            }
        }
        finally
        {
            FramebufferEmission.afterDraw();

            if (modulator > 1F)
            {
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            }

            if (viaUniform)
            {
                if (own != null)
                {
                    OutlineGeometryPaint.capture(used, false);
                }

                OutlineCut.NONE.apply(used);
            }

            RenderSystem.setShaderTexture(0, white);
        }
    }

    private static void glowFlat(OutlineMobShells.Scope scope, ShaderProgram program, OutlineGeometryStyle style, float grow, List<OutlineMobCuboid> flat, float[] color)
    {
        for (OutlineMobCuboid cuboid : flat)
        {
            OutlineFlatImage image = OutlineFlatImage.of(scope.textures.getOrDefault(cuboid.layer, 0));
            float alpha = scope.opacityOf(cuboid);

            if (image == null || alpha <= 0F)
            {
                continue;
            }

            for (OutlineMobCuboid.FlatFace face : cuboid.flat)
            {
                FlatMesh surface = cuboid.surface(face);
                OutlineMobWalls.Shape shape = OutlineMobWalls.shape(image, surface, grow, OutlineMobWalls.isRing(surface, alpha));
                Matrix4f matrix = cuboid.flatMatrix(face);

                OutlineMobWalls.drawSheet(program, matrix, scope.toForm, surface.sheet(), shape.rects(), OutlineMobShells.SLAB, color, LightmapTextureManager.MAX_LIGHT_COORDINATE, true, false, null);

                if (style.walls())
                {
                    OutlineMobWalls.draw(program, matrix, scope.toForm, surface.sheet(), shape.segments(), surface.growZ(grow), color, LightmapTextureManager.MAX_LIGHT_COORDINATE, true, false, null);
                }
            }
        }
    }

    private static List<OutlineMobCuboid> reachedBy(List<OutlineMobCuboid> cuboids, ColorPassPlan.Step step)
    {
        List<OutlineMobCuboid> reached = new ArrayList<>();

        for (OutlineMobCuboid cuboid : cuboids)
        {
            if (step.reaches(cuboid.bone == null ? null : LimbTarget.boneId(cuboid.bone)))
            {
                reached.add(cuboid);
            }
        }

        return reached;
    }

    static void glintOrDefer(OutlineMobShells.Scope scope)
    {
        if (scope.glint == null || !VanillaFormColorPass.usesPack() || scope.bodyMask == 0 || scope.replaying || PackBodyMask.supports(BBSShaders.program(ShaderProgramKeys.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL)))
        {
            OutlineMobGlint.draw(scope);

            return;
        }

        OutlineMobLayers keptSet = scope.set;
        List<OutlineGeometryLayer> keptLayers = scope.layers;
        float keptOpacity = scope.opacity;
        GlintTable keptGlint = scope.glint;
        ColorPassPlan keptPlan = scope.plan;

        boolean queued = SoftFlatDraw.deferPostComposite(false, false, true, () -> SoftFlatDraw.eyeDistanceSq(scope.root), () -> VanillaFormColorPass.forcingNativePrograms(() -> GlintModelPass.forcingOwnProgram(() ->
        {
            OutlineMobLayers nowSet = scope.set;
            List<OutlineGeometryLayer> nowLayers = scope.layers;
            float nowOpacity = scope.opacity;
            GlintTable nowGlint = scope.glint;
            ColorPassPlan nowPlan = scope.plan;
            boolean nowReplaying = scope.replaying;

            scope.set = keptSet;
            scope.layers = keptLayers;
            scope.opacity = keptOpacity;
            scope.glint = keptGlint;
            scope.plan = keptPlan;
            scope.replaying = true;
            scope.bodyMask = scope.renderMask(scope.showsOverBody());

            try
            {
                OutlineMobGlint.draw(scope);
            }
            finally
            {
                if (scope.bodyMask != 0)
                {
                    RenderSystem.setShaderTexture(3, 0);
                }

                scope.bodyMask = 0;
                scope.set = nowSet;
                scope.layers = nowLayers;
                scope.opacity = nowOpacity;
                scope.glint = nowGlint;
                scope.plan = nowPlan;
                scope.replaying = nowReplaying;
            }
        })));

        if (!queued)
        {
            OutlineMobGlint.draw(scope);
        }
    }

    private OutlineMobGlow()
    {}
}
