package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.RenderStateGuard;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationEntity;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.effects.color.render.ColorShaders;
import mchorse.bbs_mod.effects.color.render.MobColorLimbs;
import mchorse.bbs_mod.effects.color.render.ModelGlowRenderer;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintAlphaMask;
import mchorse.bbs_mod.effects.glint.render.GlintAtlasPass;
import mchorse.bbs_mod.effects.glint.render.GlintContext;
import mchorse.bbs_mod.effects.glint.render.GlintFormUvConsumer;
import mchorse.bbs_mod.effects.glint.render.GlintLayers;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.effects.glint.render.GlintVanillaPass;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineMobShells;
import mchorse.bbs_mod.forms.renderers.outline.geometry.ShellGroupPasses;
import mchorse.bbs_mod.forms.renderers.utils.AverageColors;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;

import org.lwjgl.opengl.GL11;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/**
 * Executes mob rendering passes: color effects, shader-pack passes, BBS no-shading replay,
 * glint passes, soft piece deferral, and outline silhouette capture.
 */
public final class MobEffectDraw
{
    private final Host host;
    private MobPackColorPass packColors;
    private boolean bbsProgram;
    private float shaderGain = 1F;

    public MobEffectDraw(Host host)
    {
        this.host = host;
    }

    public void replay(MobDrawSpec draw)
    {
        try (RenderStateGuard guard = new RenderStateGuard())
        {
            if (!draw.ui())
            {
                BBSRendering.setupMatchingWorldDiffuseLighting();
            }

            if (draw.capture() != null || draw.ui())
            {
                this.drawMob(draw);

                return;
            }

            MobForm form = this.host.form();

            try (OutlineMobShells.Scope shells = OutlineMobShells.begin(
                form, false,
                draw.tint() == null ? 1F : ShellGroupPasses.formOpacityOf(VanillaFormColorPass.wholePlanOf(form), draw.tint().a),
                draw.stack(), draw.light(), VanillaFormColorPass.wholePlanOf(form), draw.bounds(),
                draw.glint() == null ? null : GlintModifierPlans.tableOf(form)))
            {
                this.drawMob(draw);
            }
        }
    }

    public void replayWithBbsProgram(MobDrawSpec draw)
    {
        this.bbsProgram = true;

        try
        {
            VanillaFormColorPass.forcingNativePrograms(() -> GlintModelPass.forcingOwnProgram(() -> this.replay(draw)));
        }
        finally
        {
            this.bbsProgram = false;
        }
    }

    public void drawWithoutBody(MobDrawSpec draw)
    {
        try (RenderStateGuard guard = new RenderStateGuard())
        {
            RenderSystem.colorMask(false, false, false, false);
            RenderSystem.depthMask(false);

            ModelOutlineRenderer.get().opacity(1F, () -> this.drawMob(draw));
        }
    }

    public void captureOutline(MobDrawSpec draw, float opacity)
    {
        ModelOutlineRenderer outline = ModelOutlineRenderer.get();

        if (!outline.isActive() || opacity <= 0F)
        {
            return;
        }

        MobDrawSpec silhouette = new MobDrawSpec(
            SoftFlatDraw.copyOf(draw.stack()), draw.light(), draw.overlay(), draw.target(), null, draw.baked(), draw.delta(),
            null, false, draw.ui(), draw.values(), draw.pose().copy(), draw.poseOverlay().copy(), draw.texture(),
            draw.only(), draw.dragon(), null, ColorPassPlan.EMPTY, draw.bounds(), null, -1, draw.limbs(), draw.motion(), draw.shape(), draw.bevel()
        );

        try (RenderStateGuard guard = new RenderStateGuard())
        {
            RenderSystem.colorMask(false, false, false, false);
            RenderSystem.depthMask(false);

            outline.opacity(opacity, () -> this.drawMob(silhouette));
        }
    }

    /** Works out where the points of a mob that is drawn later are, for what is stuck to it. The later draw does not have to do it again. A mob can be drawn in several, with some bones each. */
    public void prepareShape(MobDrawSpec draw)
    {
        Runnable pass = () -> OutlineMobShells.without(() -> this.withEntityState(draw, () -> this.dispatch(draw, (layer) -> DiscardingVertexConsumer.create(), draw.light())));

        if (draw.shape() == null || !draw.shape().movesPoints())
        {
            return;
        }

        if (draw.limbs() == null)
        {
            pass.run();
        }
        else
        {
            MobLimbFilter.during(draw.limbs(), pass);
        }
    }

    public boolean deferPieces(MobDrawSpec draw)
    {
        boolean pieces = BBSSettings.mobPieceSorting == null || BBSSettings.mobPieceSorting.get();
        boolean sorted = BBSSettings.mobFaceSorting == null || BBSSettings.mobFaceSorting.get();

        if (!pieces || !sorted || draw.tint() == null || draw.tint().a >= 1F)
        {
            return false;
        }

        MobCapture capture = new MobCapture();

        try (MobCapture ignored = capture.open())
        {
            Runnable record = () -> this.withEntityState(draw, () -> this.dispatch(draw, capture.provider(), draw.light()));

            if (draw.limbs() == null)
            {
                record.run();
            }
            else
            {
                MobLimbFilter.during(draw.limbs(), record);
            }
        }

        if (capture.cuboidCount() == 0)
        {
            capture.recycle();

            return false;
        }

        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix());
        boolean rest = capture.has(-1);
        double[] distances = new double[capture.cuboidCount()];
        int entries = rest ? 1 : 0;

        for (int i = 0; i < distances.length; i++)
        {
            distances[i] = capture.distanceSq(i, modelView);
            entries += distances[i] >= 0D ? 1 : 0;
        }

        capture.retain(entries);

        double farthest = 0D;

        for (int i = 0; i < distances.length; i++)
        {
            if (distances[i] >= 0D)
            {
                double distance = distances[i];

                farthest = Math.max(farthest, distance);
                this.deferPiece(draw, capture, i, () -> distance);
            }
        }

        if (rest)
        {
            farthest = Math.max(farthest, SoftFlatDraw.eyeDistanceSq(draw.stack()));
            this.deferPiece(draw, capture, -1, () -> SoftFlatDraw.eyeDistanceSq(draw.stack()));
        }

        OutlineMobShells.noteQueued(farthest);

        return true;
    }

    private void deferPiece(MobDrawSpec draw, MobCapture capture, int piece, DoubleSupplier distance)
    {
        MobDrawSpec entry = draw.withPiece(capture, piece, MobColorLimbs.planOfBone(draw.colors(), draw.bounds(), capture.boneOf(piece)));
        boolean queued = SoftFlatDraw.tryDefer(draw.tint().a, draw.ui(), false, true, distance, () ->
        {
            try
            {
                this.replay(entry);
            }
            finally
            {
                capture.release();
            }
        });

        if (!queued)
        {
            capture.release();
        }
    }

    /** The bones of the mob and what is drawn with each one, as a draw would place them; nothing is drawn. */
    public MobMeasure measure(MobDrawSpec draw)
    {
        MobMeasure measure = new MobMeasure((layer, cuboid, tint) -> this.colorOf(draw, layer, cuboid, tint));
        Runnable pass = () -> measure.during(() -> this.withEntityState(draw, measure, () -> MobDispatch.draw(
            this.host.entity(), MobVisualStateApplier.deathDelta(draw.values().visual(), draw.delta()), draw.stack(),
            (layer) ->
            {
                measure.setLayer(layer);

                return DiscardingVertexConsumer.create();
            }, draw.light()
        )));

        if (draw.limbs() == null)
        {
            pass.run();
        }
        else
        {
            MobLimbFilter.during(draw.limbs(), pass);
        }

        return measure;
    }

    /** What is seen on a cube of the mob, with the texture of the form where it takes the place of the one of its layer. */
    private int colorOf(MobDrawSpec draw, RenderType layer, ModelPart.Cube cuboid, int tint)
    {
        ResourceLocation texture = layer == null ? null : GlintLayers.textureOf(layer).orElse(null);
        Link own = texture == null ? null : new Link(texture.getNamespace(), texture.getPath());
        Link shown = draw.texture() != null && (draw.only() == null || draw.only().equals(own)) ? draw.texture() : own;
        int color = shown == null ? -1 : AverageColors.tinted(AverageColors.cuboid(shown, cuboid, tint), this.host.form().color.get().getRGBColor());

        return color < 0 ? FormUtilsClient.getRenderer(this.host.form()).averageColor() : color;
    }

    public void drawMob(MobDrawSpec draw)
    {
        if (draw.limbs() == null)
        {
            this.drawMobBones(draw);
        }
        else
        {
            MobLimbFilter.during(draw.limbs(), () -> this.drawMobBones(draw));
        }
    }

    private void drawMobBones(MobDrawSpec draw)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        boolean[] bound = {false};
        boolean translucent = draw.tint() != null && draw.tint().a < 1F && !BBSRendering.isIrisShadowPass();
        FormRenderingContext picking = draw.picking();
        boolean sorted = BBSSettings.mobFaceSorting == null || BBSSettings.mobFaceSorting.get();
        boolean[] depthOnly = {false};
        CompiledShaderProgram[] effect = new CompiledShaderProgram[1];

        MobPbrIntensity intensity = new MobPbrIntensity(this.host.form());

        this.setupLayerHijack(draw, picking, translucent, bound, depthOnly, effect, intensity);

        try
        {
            if (draw.tint() != null)
            {
                consumers.setSubstitute(BBSRendering.getColorConsumer(draw.tint()));
            }

            GlintLayers.fadedBy(translucent ? draw.tint().a : 1F, () ->
            {
                this.withEntityState(draw, () -> this.executeBodyAndGlint(draw, consumers, picking, translucent, sorted, bound, depthOnly, effect));
                consumers.endBatch();
            });
        }
        finally
        {
            intensity.close();

            /* Gives the alpha of the buffer back (a color effect closes it) and closes the second attachment, with or without a pack */
            FramebufferEmission.afterDraw();

            if (draw.tint() != null)
            {
                consumers.setSubstitute(null);
            }

            if (translucent)
            {
                RenderSystem.colorMask(true, true, true, true);
            }

            if (translucent && !draw.depthWrite())
            {
                RenderSystem.depthMask(true);
            }

            CustomVertexConsumerProvider.clearRunnables();
        }

        RenderSystem.enableDepthTest();
    }

    private void setupLayerHijack(MobDrawSpec draw, FormRenderingContext picking, boolean translucent, boolean[] bound, boolean[] depthOnly, CompiledShaderProgram[] effect, MobPbrIntensity intensity)
    {
        if (picking != null)
        {
            CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
            {
                if (draw.texture() != null && MobDefaultTextureResolver.replaces(layer, draw.only()))
                {
                    bindTexture(draw.texture());
                    bound[0] = true;
                }

                this.host.setupPicker(picking);
                RenderSystem.setShader(BBSShaders.getPickerModelsProgram());
            });

            return;
        }

        CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
        {
            if (draw.texture() != null && MobDefaultTextureResolver.replaces(layer, draw.only()))
            {
                bindTexture(draw.texture());
                bound[0] = true;
            }

            if (this.packColors != null)
            {
                this.packColors.layer(layer);
            }

            MobPackColorPass.applyGain(this.shaderGain);

            if (effect[0] != null)
            {
                RenderSystem.enableBlend();
                RenderSystem.setShader(effect[0]);

                /* The layer set its own blend when it started: the darkening of a negative glow differs from a glow only by its blending (it keeps what is there, taking light from it), so it is set again */
                if (effect[0] == BBSShaders.getSurfaceEmission(true))
                {
                    RenderSystem.blendFunc(GL11.GL_ZERO, GL11.GL_ONE_MINUS_SRC_ALPHA);
                    RenderSystem.depthMask(false);
                    RenderSystem.depthFunc(GL11.GL_LEQUAL);
                }

                /* A framebuffer form being filled (with or without a pack): the effect keeps the alpha of the buffer, and with the second attachment it writes that too (see FramebufferEmission) */
                FramebufferEmission.onProgram(effect[0]);
            }
            else if (!translucent && FramebufferEmission.filling() && FramebufferEmission.claimTexture(RenderSystem.getShaderTexture(0)))
            {
                /* A framebuffer form being filled, and the texture of the mob has PBR: the program of the model, which writes the attachments (see FramebufferEmission) */
                CompiledShaderProgram model = BBSShaders.getModel();

                RenderSystem.setShader(BBSShaders.getModel());
                FramebufferEmission.prepareMeshProgram(model);
                FramebufferEmission.onProgram(model);
            }
            else if (FramebufferEmission.filling() && RenderSystem.getShader() != null)
            {
                /* A layer of the mob with another program: it covers the emission drawn under it (see FramebufferEmission) */
                FramebufferEmission.coverOpacity(draw.tint() == null ? 1F : draw.tint().a);
                FramebufferEmission.onProgram(RenderSystem.getShader());
            }

            /* The program the layer ended up with takes the intensity of the form */
            intensity.apply(RenderSystem.getShader());

            if (translucent)
            {
                RenderSystem.enableBlend();

                if (effect[0] == null && (this.packColors == null || !this.packColors.isRedraw()) && !GlintLayers.isVanillaGlint(layer))
                {
                    RenderSystem.defaultBlendFunc();
                }

                if (depthOnly[0])
                {
                    RenderSystem.colorMask(false, false, false, false);
                    RenderSystem.depthMask(true);
                }
                else if (!draw.depthWrite())
                {
                    RenderSystem.depthMask(false);
                }
            }
        });
    }

    private void executeBodyAndGlint(MobDrawSpec draw, CustomVertexConsumerProvider consumers, FormRenderingContext picking, boolean translucent, boolean sorted, boolean[] bound, boolean[] depthOnly, CompiledShaderProgram[] effect)
    {
        if (translucent && picking == null && sorted)
        {
            if (this.isPlain(draw))
            {
                try (MobQuadSorter sorter = MobQuadSorter.begin())
                {
                    this.renderEntity(draw, consumers, draw.light());
                    sorter.flush();
                }
            }
            else
            {
                this.renderEffects(draw, consumers, bound, effect, true);
            }
        }
        else if (translucent && picking == null)
        {
            depthOnly[0] = true;
            this.renderEntity(draw, consumers, draw.light());
            consumers.endBatch();

            depthOnly[0] = false;
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            bound[0] = false;

            if (this.isPlain(draw))
            {
                this.renderEntity(draw, consumers, draw.light());
            }
            else
            {
                this.renderEffects(draw, consumers, bound, effect, false);
            }
        }
        else if (picking == null && !this.isPlain(draw))
        {
            this.renderEffects(draw, consumers, bound, effect, false);
        }
        else
        {
            this.renderEntity(draw, consumers, draw.light());
        }

        if (draw.glint() != null)
        {
            this.drawGlint(draw, consumers, bound);
        }
    }

    private void withEntityState(MobDrawSpec draw, Runnable body)
    {
        Matrix4f root = draw.stack().last().pose();

        MobShape.during(draw.shape(), root, () -> MobBevel.during(draw.bevel(), root, () -> this.withEntityState(draw, null, body)));
    }

    /** @param measure what takes the bones when the draw is only measured, or {@code null} */
    private void withEntityState(MobDrawSpec draw, MobMeasure measure, Runnable body)
    {
        if (draw.capture() != null)
        {
            draw.stack().pushPose();

            try
            {
                if (draw.dragon())
                {
                    draw.stack().mulPose(Axis.YP.rotation(MathUtils.PI));
                }

                body.run();
            }
            finally
            {
                draw.stack().popPose();
            }

            return;
        }

        Entity entity = this.host.entity();
        LivingEntity mob = entity instanceof LivingEntity living ? living : null;
        FormRenderingContext picking = draw.picking();
        Runnable restoreState = null;
        Runnable restoreClock = null;

        draw.stack().pushPose();

        try
        {
            if (mob != null && draw.baked() != null)
            {
                restoreState = MobAnimationCapture.apply(mob, draw.baked());
            }
            else if (mob != null && draw.target() != null)
            {
                restoreState = MobMotionSync.syncHeldMotion(mob, draw.target());
            }

            if (mob != null && draw.baked() == null && draw.motion() != null)
            {
                Runnable held = restoreState;
                Runnable motion = MobMotionSync.applyMotion(mob, draw.motion());

                restoreState = held == null ? motion : () ->
                {
                    motion.run();
                    held.run();
                };
            }

            /* A copy replays the clock its state was baked with; a live mob takes the one of its replay now */
            if (mob != null && draw.baked() == null && draw.target() != null)
            {
                restoreClock = MobAnimationClock.enter(mob, draw.target(), mob.tickCount - draw.target().getAge(), draw.delta());
            }

            if (draw.dragon())
            {
                draw.stack().mulPose(Axis.YP.rotation(MathUtils.PI));
            }

            if (mob != null)
            {
                int v = draw.overlay() >> 16 & 0xFFFF;

                mob.hurtTime = v != 10 ? 100 : 0;
            }

            if (picking != null)
            {
                MobPoseRenderContext.enterPicking(this.host.skeleton(), draw.pose(), draw.poseOverlay(), picking.stencilMap);
            }
            else if (measure != null)
            {
                MobPoseRenderContext.enterMeasuring(this.host.skeleton(), draw.pose(), draw.poseOverlay(), measure);
            }
            else
            {
                MobPoseRenderContext.enter(this.host.skeleton(), draw.pose(), draw.poseOverlay());
            }

            if (entity instanceof PlayerAnimationEntity player)
            {
                player.prepare(draw.target());
                /* The progress of the draw may run on the clock of a replay or of a copy, which does not give the partial tick */
                player.setTransition(draw.delta());
            }

            try (MobAnimationRenderScope animation = new MobAnimationRenderScope(entity, draw.values(), draw.delta()))
            {
                body.run();
            }
            finally
            {
                if (entity instanceof PlayerAnimationEntity player)
                {
                    player.clearAnimationTarget();
                }

                MobPoseRenderContext.exit();
            }
        }
        finally
        {
            draw.stack().popPose();

            if (restoreClock != null)
            {
                restoreClock.run();
            }

            if (restoreState != null)
            {
                restoreState.run();
            }
        }
    }

    private void renderEntity(MobDrawSpec draw, CustomVertexConsumerProvider consumers, int light)
    {
        if (draw.capture() != null)
        {
            draw.capture().replay(consumers, draw.piece(), draw.light(), light, true);

            return;
        }

        this.dispatch(draw, consumers, light);
    }

    /** Has the renderer of the game draw the mob, with the points of its faces where the geometry modifiers leave them. */
    private void dispatch(MobDrawSpec draw, MultiBufferSource consumers, int light)
    {
        boolean live = consumers instanceof CustomVertexConsumerProvider && !MobQuadSorter.isActive();

        MobShape.moving(MobDefaultTextureResolver.filterProvider(consumers, draw.texture(), draw.only()), live, (provider) -> MobDispatch.draw(
            this.host.entity(), MobVisualStateApplier.deathDelta(draw.values().visual(), draw.delta()), draw.stack(), provider, light
        ));
    }

    private boolean isPlain(MobDrawSpec draw)
    {
        return !this.bbsProgram && draw.colors().isEmpty() && (draw.capture() != null || ModelOutlineRenderer.get().namedLimbs().isEmpty());
    }

    private void renderEffects(MobDrawSpec draw, CustomVertexConsumerProvider consumers, boolean[] bound, CompiledShaderProgram[] program, boolean sorted)
    {
        if (draw.capture() != null)
        {
            this.renderEffectPasses(draw, draw.colors(), consumers, bound, program, sorted);

            return;
        }

        ModelOutlineRenderer outline = ModelOutlineRenderer.get();

        MobColorLimbs.run(draw.colors(), draw.bounds(), outline.namedLimbs(), outline::reachSignature, (plan, filter, limb) ->
        {
            if (filter == null)
            {
                this.renderEffectPasses(draw, plan, consumers, bound, program, sorted);
            }
            else
            {
                MobLimbFilter.during(filter, () -> outline.route(limb, () -> this.renderEffectPasses(draw, plan, consumers, bound, program, sorted)));
            }
        });
    }

    private void renderEffectPasses(MobDrawSpec draw, ColorPassPlan plan, CustomVertexConsumerProvider consumers, boolean[] bound, CompiledShaderProgram[] program, boolean sorted)
    {
        if (this.bbsProgram && plan.isEmpty())
        {
            this.drawBbsProgram(draw, consumers, bound, program, sorted);

            return;
        }

        if (MobPackColorPass.isActive())
        {
            this.renderPackPass(draw, plan, consumers, bound, program, sorted);

            return;
        }

        Color base = draw.tint() == null ? Color.white() : draw.tint();

        VanillaFormColorPass.run(plan, draw.bounds(), draw.stack(), base, draw.light(),
            (selected, shade, illumination) -> this.drawShaded(draw, consumers, bound, program, sorted, selected, shade, illumination));
    }

    private void drawBbsProgram(MobDrawSpec draw, CustomVertexConsumerProvider consumers, boolean[] bound, CompiledShaderProgram[] program, boolean sorted)
    {
        CompiledShaderProgram model = BBSShaders.getModel();

        if (model.getUniform("NormalMat") != null)
        {
            model.getUniform("NormalMat").set(new Matrix3f());
        }

        this.drawShaded(draw, consumers, bound, program, sorted, () -> model, draw.tint() == null ? Color.white() : draw.tint(), draw.light());
    }

    private void renderPackPass(MobDrawSpec draw, ColorPassPlan plan, CustomVertexConsumerProvider consumers, boolean[] bound, CompiledShaderProgram[] program, boolean sorted)
    {
        Color base = draw.tint() == null ? Color.white() : draw.tint();

        if (!plan.isHaloOnly())
        {
            this.drawPackPass(draw, consumers, bound, sorted, MobPackColorPass.shaderSteps(plan.shaderSteps(), draw.bounds(), draw.stack()), null, draw.light());
        }

        for (ColorPassPlan.Step step : plan.passes(ColorPassPlan.Kind.GLOW))
        {
            SurfaceColor glow = new SurfaceColor(step.a(), step.b(), step.c(), step.d(), SpatialColorMask.DISABLED, step.e(), step.flatMix());

            if (glow.intensity() == 0F)
            {
                continue;
            }

            ColorPassPlan layers = ColorPassPlan.of(step);

            ModelGlowRenderer.get().capture(glow, layers, draw.bounds(), draw.stack(), ColorShaders.ENTITY, base,
                (selected, shade, illumination) -> this.drawShaded(draw, consumers, bound, program, sorted, selected, shade, illumination));

            if (layers.isHaloOnly())
            {
                continue;
            }

            Color emission = base.copy();
            float magnitude = Math.min(65504F, Math.max(1F, Math.abs(glow.intensity())));

            emission.r *= magnitude;
            emission.g *= magnitude;
            emission.b *= magnitude;

            float gain = MobPackColorPass.gainOf(emission);

            this.drawPackRedraw(draw, consumers, bound, sorted, MobPackColorPass.redraw(
                glow, 2, layers, draw.bounds(), draw.stack(),
                glow.intensity() > 0F ? GL11.GL_SRC_ALPHA : GL11.GL_ZERO,
                glow.intensity() > 0F ? GL11.GL_ONE : GL11.GL_ONE_MINUS_SRC_ALPHA, gain
            ), MobPackColorPass.unitOf(emission, gain));
        }

        for (ColorPassPlan.Step step : plan.passes(ColorPassPlan.Kind.LUMINOUS))
        {
            SurfaceColor paint = new SurfaceColor(step.a(), step.b(), step.c(), step.d(), SpatialColorMask.DISABLED);

            this.drawPackRedraw(draw, consumers, bound, sorted, MobPackColorPass.redraw(
                paint, 3, ColorPassPlan.of(step), draw.bounds(), draw.stack(),
                GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1F
            ).emitting(1F), new Color().set(1F, 1F, 1F, base.a));
        }
    }

    private void drawPackRedraw(MobDrawSpec draw, CustomVertexConsumerProvider consumers, boolean[] bound, boolean sorted, MobPackColorPass pass, Color color)
    {
        try (RenderPassState state = new RenderPassState())
        {
            this.drawPackPass(draw, consumers, bound, sorted, pass, color, LightTexture.FULL_BRIGHT);
        }
    }

    private void drawPackPass(MobDrawSpec draw, CustomVertexConsumerProvider consumers, boolean[] bound, boolean sorted, MobPackColorPass pass, Color shade, int light)
    {
        try (pass)
        {
            this.packColors = pass;
            bound[0] = false;

            if (shade != null)
            {
                consumers.setSubstitute(BBSRendering.getColorConsumer(shade));
            }

            this.renderEntityMaybeSorted(draw, consumers, light, sorted);
            consumers.endBatch();
        }
        finally
        {
            this.packColors = null;

            if (shade != null)
            {
                consumers.setSubstitute(draw.tint() == null ? null : BBSRendering.getColorConsumer(draw.tint()));
            }
        }
    }

    private void drawShaded(MobDrawSpec draw, CustomVertexConsumerProvider consumers, boolean[] bound, CompiledShaderProgram[] program, boolean sorted, Supplier<CompiledShaderProgram> selected, Color shade, int illumination)
    {
        program[0] = VanillaFormColorPass.shaderOf(selected);
        bound[0] = false;

        float gain = program[0] == null ? 1F : MobPackColorPass.gainOf(shade);

        this.shaderGain = gain;

        if (program[0] != null || draw.tint() != null)
        {
            consumers.setSubstitute(BBSRendering.getColorConsumer(gain == 1F ? shade : MobPackColorPass.unitOf(shade, gain)));
        }

        try
        {
            this.renderEntityMaybeSorted(draw, consumers, illumination, sorted);
            consumers.endBatch();
        }
        finally
        {
            /* The effect that was just drawn closed the alpha of the buffer: it is given back before whatever draws next */
            FramebufferEmission.afterDraw();
            program[0] = null;
            this.shaderGain = 1F;
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            consumers.setSubstitute(null);
        }
    }

    private void renderEntityMaybeSorted(MobDrawSpec draw, CustomVertexConsumerProvider consumers, int light, boolean sorted)
    {
        if (sorted)
        {
            try (MobQuadSorter sorter = MobQuadSorter.begin())
            {
                this.renderEntity(draw, consumers, light);
                sorter.flush();
            }
        }
        else
        {
            this.renderEntity(draw, consumers, light);
        }
    }

    private void drawGlint(MobDrawSpec draw, CustomVertexConsumerProvider consumers, boolean[] bound)
    {
        consumers.endBatch();

        if (this.drawOwnGlint(draw, consumers, bound))
        {
            return;
        }

        Matrix4f toForm = new Matrix4f(draw.stack().last().pose());
        Matrix3f normalToForm = new Matrix3f(draw.stack().last().normal());
        boolean invertible = Math.abs(toForm.determinant()) > 1.0E-8F && Math.abs(normalToForm.determinant()) > 1.0E-8F;

        if (invertible)
        {
            toForm.invert();
            normalToForm.invert();
        }

        GlintLayers.withMasks(() -> GlintVanillaPass.render(
            glintOf(draw), draw.tint() == null ? 1F : draw.tint().a, GlintFamily.ENTITY, true,
            (layer) -> GlintLayers.isVanillaGlint(layer) || GlintLayers.isNotGeometry(layer),
            MobEffectDraw::limited,
            () ->
            {
                boolean form = invertible && GlintContext.isFormMapping();
                boolean shader = form && GlintAlphaMask.supports(GlintAlphaMask.programOf(GlintFamily.ENTITY));

                if (form && !shader)
                {
                    consumers.setSubstitute((buffer) -> new GlintFormUvConsumer(buffer, toForm, normalToForm));
                }

                try
                {
                    GlintAlphaMask.withFormMatrix(shader ? toForm : null, () ->
                    {
                        this.renderEntity(draw, consumers, draw.light());
                        consumers.endBatch();
                    });
                }
                finally
                {
                    if (form && !shader)
                    {
                        consumers.setSubstitute(null);
                    }
                }
            }
        ));
    }

    private boolean drawOwnGlint(MobDrawSpec draw, CustomVertexConsumerProvider consumers, boolean[] bound)
    {
        Consumer<RenderType> base = CustomVertexConsumerProvider.getHijack();
        float opacity = draw.tint() == null ? 1F : draw.tint().a;

        try
        {
            return GlintAtlasPass.renderOwn(glintOf(draw), opacity, draw.stack(), draw.light(), MobEffectDraw::limited, (program, style, glint, mask) ->
            {
                bound[0] = false;
                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    if (base != null)
                    {
                        base.accept(layer);
                    }

                    GlintAtlasPass.setup(program, style, glint, RenderSystem.getShaderTexture(0));
                });
                consumers.setLayerSubstitute((layer) -> GlintLayers.isVanillaGlint(layer) || GlintLayers.isNotGeometry(layer) ? null : layer);

                try
                {
                    this.renderEntity(draw, consumers, draw.light());
                    consumers.endBatch();
                }
                finally
                {
                    consumers.setLayerSubstitute(null);
                }
            });
        }
        finally
        {
            GlintAtlasPass.finish();

            if (base != null)
            {
                CustomVertexConsumerProvider.hijackVertexFormat(base);
            }
        }
    }

    private static GlintTable glintOf(MobDrawSpec draw)
    {
        if (draw.capture() == null || draw.glint() == null)
        {
            return draw.glint();
        }

        String bone = draw.capture().boneOf(draw.piece());

        return draw.glint().forLimb(bone == null ? null : LimbTarget.boneId(bone));
    }

    private static void limited(Set<String> limbs, Runnable draw)
    {
        Set<String> bones = new HashSet<>();

        for (String limb : limbs)
        {
            bones.add(limb.startsWith(LimbTarget.LIMB_SEGMENT + "/") ? limb.substring(LimbTarget.LIMB_SEGMENT.length() + 1) : limb);
        }

        MobLimbFilter.during(MobLimbFilter.only(bones), draw);
    }

    private static void bindTexture(Link link)
    {
        if (link != null)
        {
            BBSModClient.getTextures().bindTexture(link);
        }
    }

    public interface Host
    {
        MobForm form();

        Entity entity();

        MobSkeleton skeleton();

        void setupPicker(FormRenderingContext picking);
    }
}
