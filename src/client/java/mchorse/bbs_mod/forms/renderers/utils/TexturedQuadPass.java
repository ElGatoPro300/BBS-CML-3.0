package mchorse.bbs_mod.forms.renderers.utils;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.holes.PlacedFormats;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.FlatQuadGlow;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.PackEmission;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.forms.utils.CurvedPlaneGeometry;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.outline.geometry.FlatGlintSpace;
import mchorse.bbs_mod.forms.renderers.outline.geometry.FlatShellRoutes;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineFlatContour;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineFlatPass;
import mchorse.bbs_mod.forms.renderers.outline.geometry.ShellGroupPasses;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.modifiers.bevel.BevelGrounds;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySheet;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.iris.MaterialUniformScope;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferBuilder.BuiltBuffer;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

import java.util.Set;
import java.util.function.Supplier;

/**
 * Shared double-sided textured quad draw pass for flat forms (billboard, video, framebuffer):
 * handles color modifiers, glow/pack emission, glint, outline shells/contours, and soft deferral.
 */
public final class TexturedQuadPass
{
    /* Pulls the sort key of a face toward the camera so a soft mesh nearly coplanar with it is drawn before it. */
    private static final double SOFT_FACE_NEAR_BIAS = 0.05D;

    public static void submit(Spec spec)
    {
        MatrixStack drawStack = SoftFlatDraw.copyOf(spec.matrices());
        Form form = spec.form();
        Texture texture = spec.texture();
        /* On something rounded it goes along it. One that turns to the camera is on nothing */
        boolean turns = form instanceof BillboardForm image ? image.billboard.get() : form instanceof FramebufferForm framebuffer && framebuffer.billboard.get();
        GeometrySheet ground = spec.curve() == null && !turns ? BevelGrounds.sheet(form, drawStack.peek().getPositionMatrix(), spec.quadXY()) : null;
        FlatMesh surface = ground == null ? FlatMesh.ofForm(drawStack, spec.quadXY(), spec.uvXY(), spec.curve()) : FlatMesh.ofSheet(drawStack, spec.quadXY(), spec.uvXY(), ground);
        Color color = spec.color();
        boolean ui = spec.ui();
        boolean picking = spec.picking();
        boolean still = spec.still();
        int light = spec.light();
        FlatGlintSpace space = spec.glintSpace();

        if (picking && OutlineBodyMask.drawing())
        {
            OutlineFlatPass.drawIntoMask(drawStack, surface, texture);
        }

        ColorPassPlan wholePlan = picking ? ColorPassPlan.EMPTY : VanillaFormColorPass.wholePlanOf(form);
        ColorPassPlan formPlan = ColorElementPlans.bodyOf(wholePlan);
        float formOpacity = color.a;

        color.a = formPlan.alphaOfForm(color.a);

        ColorBounds bounds = VanillaFormColorPass.quadBounds(spec.quadXY());
        /* The whole plan, with a shader pack too: the entity program the quad is drawn with is the one the pack patched (tint, grade and the non luminous paint run in it), and a program that cannot
         * take the layers still gets the unmasked ones; leaving them out dropped them for good under a pack */
        ColorPassPlan plan = VanillaFormColorPass.layerEffectsOf(formPlan, bounds);
        GlintTable glint = picking ? null : GlintModifierPlans.bodyTableOf(form);
        GlintTable shellGlint = picking ? null : GlintModifierPlans.tableOf(form);

        captureOutline(spec, surface, drawStack, color);

        Set<FlatShellRoutes.Key> routed = FlatShellRoutes.route(
            form, wholePlan, formOpacity, color.a, shellGlint, ui, picking, () -> faceDistanceSq(drawStack, surface),
            (pass) -> OutlineFlatPass.draw(form, pass.plan(), drawStack, surface, texture, still, light, pass.opacity(), ui || picking),
            (pass) -> drawShellGlint(pass, form, drawStack, surface, texture, still, light, ui || picking, space)
        );

        /* With No shading it is drawn after the shader pack composed the frame, with the BBS model shader (no light of the pack, no bloom).
         * A flat quad has no depth test there: it does not match the pack depth and would show stippled. The picture of a framebuffer form is
         * the exception: nothing else of it is in the scene depth, and without the test it shows through walls. It is tested against the opaque depth of the pack, so it stays seen behind the soft
         * forms (which write depth when they are nearly opaque) and is hidden by what is opaque. */
        if (SoftFlatDraw.tryDeferPostComposite(
            color.a, form.noshadingOpacity.get(), ui, picking, false, spec.framebufferMode(), spec.framebufferMode(), () -> faceDistanceSq(drawStack, surface),
            () ->
            {
                ShellGroupPasses.each(form, wholePlan, formOpacity, color.a, shellGlint,
                    FlatShellRoutes.unrouted(routed, (pass) -> OutlineFlatPass.draw(form, pass.plan(), drawStack, surface, texture, still, light, pass.opacity(), ui || picking)));

                VanillaFormColorPass.forcingNativePrograms(() -> drawEffects(
                    formPlan.forLimb(null).visibleIn(bounds), bounds,
                    VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, BBSShaders::getModel, drawStack, color, spec, surface
                ));
            }))
        {
            return;
        }

        Runnable draw = () ->
        {
            ShellGroupPasses.each(form, wholePlan, formOpacity, color.a, shellGlint,
                FlatShellRoutes.unrouted(routed, (pass) -> OutlineFlatPass.draw(form, pass.plan(), drawStack, surface, texture, still, light, pass.opacity(), ui || picking)));

            if (!SoftFlatDraw.hiddenBody(color.a, ui, picking))
            {
                drawEffects(plan, bounds, spec.format(), spec.shader(), drawStack, color, spec, surface);
                drawGlint(glint, color.a, texture, drawStack, space, surface, spec.overlay(), light);

                /* What the model forms inside wrote in the second attachment is added over the quad with the emission boost of the pack, so only that blooms */
                if (spec.emission() != null)
                {
                    drawEmission(spec.emission(), drawStack, surface, spec.frontNz(), color.a);
                }
            }

            ShellGroupPasses.each(form, wholePlan, formOpacity, color.a, shellGlint,
                FlatShellRoutes.unrouted(routed, (pass) -> drawShellGlint(pass, form, drawStack, surface, texture, still, light, ui || picking, space)));
        };

        if (!SoftFlatDraw.tryDefer(color.a, ui, picking, false, () -> faceDistanceSq(drawStack, surface), draw))
        {
            draw.run();
        }
        else if (BBSRendering.useIrisWorldEntityShader(true))
        {
            /* Depth stamp before post-composite draws (e.g. label glint) so a soft quad still occludes what is behind it. */
            SoftFlatDraw.deferPostComposite(ui, picking, true, () -> 1.0E30D, () -> VanillaFormColorPass.forcingNativePrograms(() ->
            {
                RenderSystem.colorMask(false, false, false, false);
                RenderSystem.depthMask(true);

                try
                {
                    OutlineFlatPass.drawDepth(form, drawStack, surface, texture, still, light, color.a, ui || picking);
                    drawEffects(ColorPassPlan.EMPTY, bounds, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, BBSShaders::getModel, drawStack, color, spec, surface);
                }
                finally
                {
                    RenderSystem.colorMask(true, true, true, true);
                    RenderSystem.depthMask(false);
                }
            }));
        }
    }

    private static void captureOutline(Spec spec, FlatMesh surface, MatrixStack drawStack, Color color)
    {
        if (spec.framebufferMode())
        {
            OutlineFlatContour.capture(drawStack, surface, color, spec.texture().id);
            OutlineFlatContour.captureShells(spec.form(), drawStack, surface, spec.texture(), false);
        }
        else if (!spec.picking())
        {
            OutlineFlatContour.capture(drawStack, surface, color, spec.texture().id);
            OutlineFlatContour.captureShells(spec.form(), drawStack, surface, spec.texture(), spec.still());
        }
    }

    private static void drawShellGlint(
        ShellGroupPasses.Pass pass, Form form, MatrixStack drawStack, FlatMesh surface,
        Texture texture, boolean still, int light, boolean immediate, FlatGlintSpace space
    )
    {
        if (space != null)
        {
            OutlineFlatPass.glint(pass.glint(), form, drawStack, surface, texture, still, pass.opacity(), light, immediate, space);
        }
        else
        {
            OutlineFlatPass.glint(pass.glint(), form, drawStack, surface, texture, still, pass.opacity(), light, immediate);
        }
    }

    private static void drawEffects(ColorPassPlan plan, ColorBounds bounds, VertexFormat format, Supplier<ShaderProgram> shader, MatrixStack drawStack, Color color, Spec spec, FlatMesh surface)
    {
        ModelSurfaceColorPass.Draw callback = (program, shade, illumination) ->
        {
            ShaderProgram effect = VanillaFormColorPass.shaderOf(program);

            if (effect == null)
            {
                drawQuad(format, shader, drawStack, shade, illumination, spec, surface);
            }
            else
            {
                drawQuad(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, () -> effect, drawStack, shade, illumination, spec, surface);
            }
        };

        VanillaFormColorPass.run(plan, bounds, drawStack, color, spec.light(), shader, callback);
    }

    private static void drawGlint(GlintTable glint, float opacity, Texture texture, MatrixStack drawStack, FlatGlintSpace space, FlatMesh surface, int overlay, int light)
    {
        if (space != null)
        {
            GlintModelPass.withDerivedNormals(() -> GlintModelPass.supportingFormUv(() -> GlintModelPass.withHullToForm(space.toForm(),
                () -> GlintModelPass.withViewToForm(space.viewToForm(),
                    () -> GlintModelPass.render(glint, opacity, GlintFamily.ENTITY, null, drawStack, texture.id, light,
                        (program, tint, illumination) -> drawGlintQuad(program, drawStack, space, surface, overlay, illumination))))));
        }
        else
        {
            GlintModelPass.supportingFormUv(() -> GlintModelPass.render(glint, opacity, GlintFamily.ENTITY, null, drawStack, texture.id, light,
                (program, tint, illumination) -> drawGlintQuad(program, drawStack, null, surface, overlay, illumination)));
        }
    }

    private static void drawGlintQuad(Supplier<ShaderProgram> program, MatrixStack matrices, FlatGlintSpace space, FlatMesh surface, int overlay, int light)
    {
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        MatrixStack.Entry entry;

        if (space != null)
        {
            MatrixStack normals = new MatrixStack();

            normals.peek().getPositionMatrix().set(matrix);
            normals.peek().getNormalMatrix().set(space.fromLocal());
            entry = normals.peek();
        }
        else
        {
            entry = matrices.peek();
        }

        GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;
        Color color = Color.white();

        gameRenderer.getLightmapTextureManager().enable();
        RenderSystem.setShader(program);

        FlatMesh shown = surface.with(program.get());
        VertexFormat format = shown.holes() == null ? program.get().getFormat() : PlacedFormats.of(program.get().getFormat());
        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(VertexFormat.DrawMode.TRIANGLES, format);
        boolean formUv = GlintModelPass.isFormUv();

        fill(format, builder, matrix, shown, color, formUv, overlay, light, entry, 1F);

        draw(builder.endNullable(), shown, overlay);
        gameRenderer.getLightmapTextureManager().disable();
    }

    /** The nearest of the faces it has now. */
    private static double faceDistanceSq(MatrixStack drawStack, FlatMesh surface)
    {
        Matrix4f eye = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(drawStack.peek().getPositionMatrix());
        double[] nearest = {Double.POSITIVE_INFINITY};

        surface.face(false, 1F, (quad) ->
        {
            Vector3f[] corners = new Vector3f[4];

            for (int i = 0; i < 4; i++)
            {
                corners[i] = eye.transformPosition(new Vector3f(quad[i * GeometrySheet.CORNER], quad[i * GeometrySheet.CORNER + 1], quad[i * GeometrySheet.CORNER + 2]));
            }

            /* Top left, top right and bottom left */
            nearest[0] = Math.min(nearest[0], faceDistanceSq(corners[3], corners[0], corners[2]));
        });

        return nearest[0] == Double.POSITIVE_INFINITY ? SoftFlatDraw.eyeDistanceSq(drawStack) : nearest[0];
    }

    private static double faceDistanceSq(Vector3f p1, Vector3f p2, Vector3f p3)
    {
        return SoftSortKey.faceDistanceSq(
            new double[] {p1.x, p1.y, p1.z},
            new double[] {p2.x - p1.x, p2.y - p1.y, p2.z - p1.z},
            new double[] {p3.x - p1.x, p3.y - p1.y, p3.z - p1.z},
            new double[] {0D, 0D, 0D},
            new double[] {0D, 0D, -1D},
            SOFT_FACE_NEAR_BIAS
        );
    }

    /**
     * Draws the emission buffer of a framebuffer form over its quad: added (the color of each texel is already multiplied by its emission), with the entity program of the pack and its emission boost, so what emits
     * blooms in its own color. It writes no depth and is pulled a little toward the camera so it shows over the first draw of the quad.
     *
     * @param opacity the opacity of the form
     */
    public static void drawEmission(Texture emission, MatrixStack matrices, FlatMesh surface, float frontNz, float opacity)
    {
        if (opacity <= 0F)
        {
            return;
        }

        GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;
        ShaderProgram program = GameRenderer.getRenderTypeEntityTranslucentProgram();
        boolean boosted = PackEmission.supports(program);
        FlatMesh shown = surface.with(program);

        gameRenderer.getLightmapTextureManager().enable();
        gameRenderer.getOverlayTexture().setupOverlayColor();

        emission.setFilter(GL11.GL_NEAREST);
        emission.setParameter(GL30.GL_TEXTURE_MAX_LEVEL, 0);
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        RenderSystem.bindTexture(emission.id);
        RenderSystem.setShaderTexture(0, emission.id);
        RenderSystem.setShader(GameRenderer::getRenderTypeEntityTranslucentProgram);

        try (RenderPassState state = new RenderPassState(); PackEmission boost = boosted ? new PackEmission(program, 1F) : null)
        {
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GL11.GL_ONE, GL11.GL_ONE);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(false);
            RenderSystem.enableCull();
            RenderSystem.enablePolygonOffset();
            RenderSystem.polygonOffset(-1F, -1F);

            draw(buildQuad(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, matrices, new Color().set(1F, 1F, 1F, opacity), shown, OverlayTexture.DEFAULT_UV, LightmapTextureManager.MAX_LIGHT_COORDINATE, frontNz), shown, OverlayTexture.DEFAULT_UV);
        }
        finally
        {
            gameRenderer.getLightmapTextureManager().disable();
            gameRenderer.getOverlayTexture().teardownOverlayColor();
        }
    }

    /** The normal and specular intensity of a billboard in the program that draws it, as a model form does with its materials. */
    private static MaterialUniformScope intensityOf(ShaderProgram program, Spec spec)
    {
        if (program == null || !(spec.form() instanceof BillboardForm billboard))
        {
            return null;
        }

        return new MaterialUniformScope(program, billboard.pbrNormalIntensity.get(), billboard.pbrSpecularIntensity.get());
    }

    private static void drawQuad(VertexFormat format, Supplier<ShaderProgram> shader, MatrixStack matrices, Color color, int light, Spec spec, FlatMesh surface)
    {
        GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;
        Texture texture = spec.texture();

        gameRenderer.getLightmapTextureManager().enable();
        gameRenderer.getOverlayTexture().setupOverlayColor();

        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        RenderSystem.bindTexture(texture.id);
        BBSModClient.getTextures().bindTexture(texture);

        if (spec.framebufferMode())
        {
            texture.setFilter(GL11.GL_NEAREST);
            texture.setParameter(GL30.GL_TEXTURE_MAX_LEVEL, 0);
        }

        /* A glow or a luminous paint of the image drawn into a framebuffer form filled with its second attachment: the program of BBS that writes it (once, with the whole brightness in the color of the
         * program, as a half-float attachment holds it; the passes that add up are for a target that cannot) */
        boolean emitting = FlatQuadGlow.ownsBlend() && !FlatQuadGlow.isCapturing() && FramebufferEmission.filling();

        if (emitting)
        {
            boolean darkening = ModelSurfaceColorPass.redrawingIntensity() < 0F;

            format = VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL;
            shader = () -> BBSShaders.getSurfaceEmission(darkening);
        }

        if (surface.holes() != null)
        {
            /* The one of the game for an image with no light has no room for them */
            if (format == VertexFormats.POSITION_TEXTURE_COLOR)
            {
                format = VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL;
                shader = BBSShaders::getFlatImage;
            }

            surface = surface.with(shader.get());
            format = surface.holes() == null ? format : PlacedFormats.of(format);
        }

        RenderSystem.setShader(shader);

        /* The vertices of the quad carry the normal already turned by the matrix of its stack: the program of BBS (the post-composite draw of No shading) must not turn it again with the NormalMat of
         * the last model it drew (a preview of the UI turned by the cursor), nor read the Unlit of the last framebuffer it filled */
        ShaderProgram drawn = RenderSystem.getShader();

        if (drawn != null && drawn.getUniform("NormalMat") != null)
        {
            drawn.getUniform("NormalMat").set(new Matrix3f());
        }

        if (drawn != null && drawn.getUniform("Unlit") != null)
        {
            /* The image drawn into the buffer of a framebuffer form under a pack is flat albedo: the pack lights the quad that shows the buffer, so the lightmap and the diffuse must not be applied here too */
            boolean flat = drawn == BBSShaders.getModel() && FramebufferEmission.inFill() && BBSRendering.isFramebufferContentUnlit();

            drawn.getUniform("Unlit").set(flat ? 1F : 0F);
        }

        if (!spec.framebufferMode())
        {
            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            RenderSystem.bindTexture(texture.id);
            texture.setFilterMipmap(spec.linear(), spec.mipmap());
        }

        boolean glow = FlatQuadGlow.ownsBlend();
        boolean capture = FlatQuadGlow.isCapturing();
        float factor = glow ? FlatQuadGlow.factor(color) : 1F;
        int passes = glow && !capture && !emitting ? FlatQuadGlow.passes(factor) : 1;

        ShaderProgram boostProgram = glow && !capture && VanillaFormColorPass.usesPack() ? shader.get() : null;
        boolean boosted = boostProgram != null && PackEmission.supports(boostProgram);

        if (boosted)
        {
            passes = 1;
        }

        float modulator = glow ? FlatQuadGlow.modulator(capture || emitting, boosted, factor) : 1F;

        if (modulator > 1F)
        {
            RenderSystem.setShaderColor(modulator, modulator, modulator, 1F);
        }

        boolean manageCull = spec.framebufferMode();
        boolean previousCull = manageCull && GL11.glIsEnabled(GL11.GL_CULL_FACE);

        if (manageCull)
        {
            if (spec.cullFaces() || glow || color.a < SoftOpacityPolicy.LIVE_DEPTH_WRITE)
            {
                RenderSystem.enableCull();
            }
            else
            {
                RenderSystem.disableCull();
            }
        }

        try (PackEmission boost = boosted ? new PackEmission(boostProgram, factor) : null; MaterialUniformScope intensity = intensityOf(drawn, spec))
        {
            for (int pass = 0; pass < passes; pass++)
            {
                Color shade = capture || boosted || emitting ? FlatQuadGlow.scaled(color, factor) : glow ? FlatQuadGlow.pass(color, factor, pass) : color;

                if (!glow)
                {
                    RenderSystem.defaultBlendFunc();
                }

                if (!capture)
                {
                    RenderSystem.enableBlend();
                }

                /* A framebuffer form being filled: the program of the model writes the attachments of the PBR of the image (see FramebufferEmission) */
                /* Also without a second attachment: a color effect keeps the alpha of the buffer (a negative glow must not empty it) */
                FramebufferEmission.coverOpacity(color.a);
                FramebufferEmission.onProgram(drawn);

                draw(buildQuad(format, matrices, shade, surface, spec.overlay(), light, spec.frontNz()), surface, spec.overlay());

                FramebufferEmission.afterDraw();
            }
        }
        finally
        {
            if (modulator > 1F)
            {
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            }

            if (manageCull)
            {
                if (previousCull)
                {
                    RenderSystem.enableCull();
                }
                else
                {
                    RenderSystem.disableCull();
                }
            }
            else
            {
                RenderSystem.activeTexture(GL13.GL_TEXTURE0);
                texture.setFilterMipmap(false, false);
            }

            gameRenderer.getLightmapTextureManager().disable();
            gameRenderer.getOverlayTexture().teardownOverlayColor();
        }
    }

    /** @param surface what the buffer was written from; the program takes the holes if it has them */
    private static void draw(BuiltBuffer built, FlatMesh surface, int overlay)
    {
        if (built == null)
        {
            return;
        }

        if (surface.holes() == null)
        {
            BufferRenderer.drawWithGlobalProgram(built);

            return;
        }

        surface.holes().begin(RenderSystem.getShader(), overlay);

        try
        {
            BufferRenderer.drawWithGlobalProgram(built);
        }
        finally
        {
            surface.holes().finish();
        }
    }

    /** @return the buffer, or {@code null} when all of it is dissolved */
    private static BuiltBuffer buildQuad(VertexFormat format, MatrixStack matrices, Color color, FlatMesh surface, int overlay, int light, float frontNz)
    {
        MatrixStack.Entry entry = matrices.peek();
        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(VertexFormat.DrawMode.TRIANGLES, format);

        fill(format, builder, entry.getPositionMatrix(), surface, color, false, overlay, light, entry, frontNz);

        return builder.endNullable();
    }

    /** Both sides of the surface. */
    private static void fill(VertexFormat format, VertexConsumer consumer, Matrix4f matrix, FlatMesh surface, Color color, boolean formUv, int overlay, int light, MatrixStack.Entry entry, float frontNz)
    {
        for (int side = 0; side < 2; side++)
        {
            int[] order = side == 0 ? FlatMesh.FRONT : FlatMesh.BACK;

            surface.face(side == 0, side == 0 ? frontNz : -frontNz, (quad) ->
            {
                for (int corner : order)
                {
                    int at = corner * GeometrySheet.CORNER;
                    float x = quad[at + 6];
                    float y = quad[at + 7];

                    fill(format, consumer, matrix, quad, at, color, formUv ? x * 2F : surface.u(x, y), formUv ? y * 2F : surface.v(x, y), surface.holes() == null ? overlay : surface.spot(x, y), light, entry);
                }
            });
        }
    }

    private static void fill(VertexFormat format, VertexConsumer consumer, Matrix4f matrix, float[] quad, int at, Color color, float u, float v, int overlay, int light, MatrixStack.Entry entry)
    {
        VertexConsumer vertex = consumer.vertex(matrix, quad[at], quad[at + 1], quad[at + 2]);
        VertexFormat source = PlacedFormats.sourceOf(format);

        if (source == VertexFormats.POSITION_TEXTURE_LIGHT_COLOR)
        {
            vertex.texture(u, v).light(light).color(color.r, color.g, color.b, color.a);
        }
        else if (source == VertexFormats.POSITION_TEXTURE_COLOR)
        {
            vertex.texture(u, v).color(color.r, color.g, color.b, color.a);
        }
        else
        {
            vertex.color(color.r, color.g, color.b, color.a).texture(u, v).overlay(overlay).light(light).normal(entry.getNormalMatrix(), quad[at + 3], quad[at + 4], quad[at + 5]);
        }

        /* The place of the holes is after all the rest */
        if (source != format)
        {
            vertex.overlay(overlay);
        }

        vertex.next();
    }

    private TexturedQuadPass()
    {}

    public record Spec(
        Form form,
        VertexFormat format,
        Texture texture,
        Supplier<ShaderProgram> shader,
        MatrixStack matrices,
        Color color,
        float[] quadXY,
        float[] uvXY,
        int overlay,
        int light,
        boolean ui,
        boolean picking,
        boolean still,
        boolean framebufferMode,
        boolean linear,
        boolean mipmap,
        float frontNz,
        boolean cullFaces,
        FlatGlintSpace glintSpace,
        CurvedPlaneGeometry.CurveConfig curve,
        Texture emission
    )
    {
        public Spec(
            Form form,
            VertexFormat format,
            Texture texture,
            Supplier<ShaderProgram> shader,
            MatrixStack matrices,
            Color color,
            float[] quadXY,
            float[] uvXY,
            int overlay,
            int light,
            boolean ui,
            boolean picking,
            boolean still,
            boolean framebufferMode,
            boolean linear,
            boolean mipmap,
            float frontNz,
            boolean cullFaces,
            FlatGlintSpace glintSpace,
            CurvedPlaneGeometry.CurveConfig curve
        )
        {
            this(form, format, texture, shader, matrices, color, quadXY, uvXY, overlay, light, ui, picking, still, framebufferMode, linear, mipmap, frontNz, cullFaces, glintSpace, curve, null);
        }

        public Spec(
            Form form,
            VertexFormat format,
            Texture texture,
            Supplier<ShaderProgram> shader,
            MatrixStack matrices,
            Color color,
            float[] quadXY,
            float[] uvXY,
            int overlay,
            int light,
            boolean ui,
            boolean picking,
            boolean still,
            boolean framebufferMode,
            boolean linear,
            boolean mipmap,
            float frontNz,
            boolean cullFaces,
            FlatGlintSpace glintSpace
        )
        {
            this(form, format, texture, shader, matrices, color, quadXY, uvXY, overlay, light, ui, picking, still, framebufferMode, linear, mipmap, frontNz, cullFaces, glintSpace, null, null);
        }
    }
}
