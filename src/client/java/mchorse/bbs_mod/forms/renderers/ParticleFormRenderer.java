package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.ColorLayerUniformScope;
import mchorse.bbs_mod.effects.color.render.ColorModifierPlans;
import mchorse.bbs_mod.effects.color.render.ParticleColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.ITickable;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.ParticleForm;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.graphics.PipelineSnippets;
import mchorse.bbs_mod.graphics.RenderPipelineUtils;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.step.ParticleStepClock;
import mchorse.bbs_mod.particles.ParticleScheme;
import mchorse.bbs_mod.particles.emitter.ParticleEmitter;
import mchorse.bbs_mod.particles.emitter.ParticleStepHold;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;

import org.joml.Matrix3f;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import java.util.function.Supplier;

public class ParticleFormRenderer extends FormRenderer<ParticleForm> implements ITickable
{
    /** The opacity the program of a shader pack is told the particles have: each one fades by itself, so it is not known. */
    private static final float FAINTEST = 0.2F;

    private static final double GLINT_PERIOD = 2048D;

    public static final RenderPipeline PARTICLE_PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(PipelineSnippets.MATRICES_FOG)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/particle"))
            .withVertexShader(Identifier.fromNamespaceAndPath("minecraft", "core/particle"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/faded_particle"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER2)
            .withVertexBinding(0, DefaultVertexFormat.PARTICLE).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL_OP, true))
            .withCull(false)
            .build()
    );

    public static final RenderPipeline PARTICLE_SHADERS_PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/particle_shaders"))
            /* 26.3 merged the entity shaders into core/entity; these defines match vanilla's translucent entity. */
            .withVertexShader(Identifier.fromNamespaceAndPath("minecraft", "core/entity"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("minecraft", "core/entity"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withShaderDefine("PER_FACE_LIGHTING")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL_OP, true))
            .withCull(false)
            .build()
    );

    private static RenderType particleLayer;
    private static RenderType particleShadersLayer;
    private static RenderType pickerParticleLayer;
    private static RenderType pickerBillboardLayer;

    public static RenderType getParticleLayer(boolean shadersEnabled, boolean picking)
    {
        if (picking)
        {
            if (shadersEnabled)
            {
                if (pickerBillboardLayer == null)
                {
                    pickerBillboardLayer = RenderPipelineUtils.sortedLayer(BBSMod.MOD_ID + "_picker_billboard", BBSShaders.pickerBillboardPipeline);
                }

                return pickerBillboardLayer;
            }

            if (pickerParticleLayer == null)
            {
                pickerParticleLayer = RenderPipelineUtils.sortedLayer(BBSMod.MOD_ID + "_picker_particle", BBSShaders.pickerParticlesPipeline);
            }

            return pickerParticleLayer;
        }

        if (shadersEnabled)
        {
            if (particleShadersLayer == null)
            {
                particleShadersLayer = RenderPipelineUtils.sortedLayer(BBSMod.MOD_ID + "_particle_shaders", PARTICLE_SHADERS_PIPELINE);
            }

            return particleShadersLayer;
        }

        if (particleLayer == null)
        {
            particleLayer = RenderPipelineUtils.sortedLayer(BBSMod.MOD_ID + "_particle", PARTICLE_PIPELINE);
        }

        return particleLayer;
    }

    private ParticleEmitter emitter;
    /** The copy a Step Interpolation keeps of the particles between steps. */
    private final ParticleStepHold stepHold = new ParticleStepHold();
    /** The colour modifiers of the form, run on the colour of every particle. */
    private final ParticleColorPass colorPass = new ParticleColorPass();
    private boolean checked;
    private boolean restart;
    private long lastParticleRevision;

    public ParticleFormRenderer(ParticleForm form)
    {
        super(form);
    }

    public ParticleEmitter getEmitter()
    {
        return this.emitter;
    }

    public void ensureEmitter(Level world, float transition)
    {
        long revision = BBSModClient.getParticles().getRevision();

        if (this.lastParticleRevision < revision)
        {
            this.lastParticleRevision = revision;
            this.checked = false;
        }

        if (!this.checked)
        {
            ParticleScheme scheme = BBSModClient.getParticles().load(this.form.effect.get());

            if (scheme != null)
            {
                this.emitter = new ParticleEmitter();
                this.emitter.setScheme(scheme);
                this.emitter.setWorld(world);
            }

            this.checked = true;
        }

        if (this.emitter != null && !BBSRendering.isIrisShadowPass() && !BBSRendering.isExternalShadowPass())
        {
            boolean lastPaused = this.emitter.paused;

            this.emitter.paused = this.form.paused.get();

            if (lastPaused != this.emitter.paused && !this.emitter.paused && this.emitter.age > 0 && !this.restart)
            {
                this.restart = true;
            }
        }
    }

    @Override
    public void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        this.ensureEmitter(Minecraft.getInstance().level, context.getTransition());

        ParticleEmitter emitter = this.emitter;

        if (emitter != null)
        {
            PoseStack stack = new PoseStack();
            int scale = (y2 - y1) / 2;

            stack.pushPose();
            stack.translate((x2 + x1) / 2, (y2 + y1) / 2, 40);
            MatrixStackUtils.scaleStack(stack, scale, scale, scale);

            this.updateTexture(context.getTransition());
            emitter.lastGlobal.set(new Vector3f(0, 0, 0));
            emitter.rotation.identity();
            emitter.renderUI(stack, context.getTransition());

            stack.popPose();
        }
    }

    @Override
    public void render3D(FormRenderingContext context)
    {
        /* A shadow bake of an addon neither casts particles nor may move the emitter or advance its hold */
        if (BBSRendering.isExternalShadowPass())
        {
            return;
        }

        this.ensureEmitter(Minecraft.getInstance().level, context.transition);

        ParticleEmitter emitter = this.emitter;

        if (emitter != null)
        {
            emitter.setUserVariables(
                this.form.user1.get(),
                this.form.user2.get(),
                this.form.user3.get(),
                this.form.user4.get(),
                this.form.user5.get(),
                this.form.user6.get()
            );

            this.updateTexture(context.getTransition());

            Matrix4f matrix = new Matrix4f(InverseView.get());

            matrix.mul(RenderSystem.getModelViewMatrixCopy());
            matrix.mul(context.posedMatrix());

            Vector3d translation = new Vector3d(matrix.getTranslation(Vectors.TEMP_3F));
            translation.add(context.camera.position.x, context.camera.position.y, context.camera.position.z);

            context.stack.pushPose();
            context.stack.setIdentity();
            Matrix4f particleView = new Matrix4f(InverseView.get()).invert();
            context.stack.mulPose(new Matrix4f(RenderSystem.getModelViewMatrixCopy()).invert().mul(particleView));

            emitter.lastGlobal.set(translation);
            emitter.rotation.set(matrix);

            if (!BBSRendering.isIrisShadowPass())
            {
                boolean shadersEnabled = BBSRendering.isIrisShadersEnabled();
                VertexFormat format = shadersEnabled ? DefaultVertexFormat.ENTITY : DefaultVertexFormat.PARTICLE;
                Supplier<GlProgram> shader = shadersEnabled
                    ? this.getShader(context, BBSShaders.vanilla(PARTICLE_SHADERS_PIPELINE), BBSShaders::getPickerBillboardProgram)
                    : this.getShader(context, BBSShaders.vanilla(PARTICLE_PIPELINE), BBSShaders::getPickerParticlesProgram);

                emitter.setupCameraProperties(context.camera);

                /* A Step holds what is drawn: the copy of the particles at the last step, until the next one */
                float stepped = ParticleStepClock.steppedTime(this.form);

                if (Float.isNaN(stepped))
                {
                    this.stepHold.clear();
                }
                else
                {
                    this.stepHold.update(emitter, stepped, context.getTransition());
                    emitter.hold = this.stepHold;
                }

                /* The colour modifiers of the form change the colour of every particle on the CPU (a picking draw is left as it is) */
                ColorPassPlan colors = context.isPicking() ? ColorPassPlan.EMPTY : ColorElementPlans.bodyOf(ColorModifierPlans.planOf(this.form));

                float half = this.form.hitboxWidth.get() / 2F;
                ColorBounds bounds = new ColorBounds(-half, 0D, -half, half, this.form.hitboxHeight.get(), half);

                emitter.colorAdjust = this.colorPass.set(colors, bounds) ? this.colorPass : null;

                /* A mask that asks to be read inside each particle needs a shader that reads it at the fragment: a program of ours,
                 * only without a shader pack (the pack draws the particles with its own program, which keeps the centre mode) */
                GlProgram masked = BBSShaders.getParticleMaskProgram();
                boolean vertex = emitter.colorAdjust != null && !context.isPicking() && masked != null
                    && this.colorPass.wantsShader() && ColorLayerUniformScope.supports(masked);
                boolean gpu = vertex && !shadersEnabled;

                /* Under a shader pack the pack draws the particles with the centre mode, and the draw of ours goes over them after the pack
                 * composed the frame (the redraws too, so they are not drawn twice) */
                boolean post = vertex && shadersEnabled && BBSModClient.getSoftTransparency().getGate().canDeferPostComposite(context.ui, context.isPicking());

                this.colorPass.suppressRedraws(post);
                this.colorPass.skipVertexSteps(post);

                try (ColorLayerUniformScope layers = gpu ? this.maskScope(masked, matrix, particleView, context.camera.position, bounds, this.colorPass.shaderPlan()) : null)
                {
                    if (gpu)
                    {
                        this.colorPass.useShader(masked, shader, (plan) -> this.maskScope(masked, matrix, particleView, context.camera.position, bounds, plan));
                    }

                    GlintTable glint = context.isPicking() ? null : GlintModifierPlans.bodyTableOf(this.form);

                    /* The particles are translucent: they are drawn back to front with the other translucent forms. The mask of our own program
                     * and the glint go in passes of their own over the particles, so with them the draw stays live */
                    boolean queued = !gpu && glint == null
                        && this.deferRender(emitter, format, shader, colors, bounds, emitter.colorAdjust != null, post, context, !Float.isNaN(stepped));

                    if (!queued)
                    {
                        emitter.render(format, gpu ? () -> masked : shader, context.stack, context.overlay, context.getTransition());
                    }

                    if (post)
                    {
                        this.deferMasked(emitter, masked, colors, bounds, matrix, particleView, context, !Float.isNaN(stepped));
                    }

                    /* The glint of the form goes over what was drawn, with the world as the space of its pattern (a picking draw has none).
                     * Under a shader pack it is drawn after the pack composed the frame, with the own program of the glint, whose Form
                     * mapping blends the three planes of the world and so does not change with the camera or stretch */
                    if (glint != null)
                    {
                        emitter.colorAdjust = null;

                        if (!(shadersEnabled && this.deferGlint(emitter, glint, colors.alphaOfForm(1F), particleView, context, !Float.isNaN(stepped))))
                        {
                            this.drawGlint(glint, colors.alphaOfForm(1F), particleView, context);
                        }
                    }
                }
                finally
                {
                    emitter.hold = null;
                    emitter.colorAdjust = null;
                    this.colorPass.clearShader();
                }
            }

            context.stack.popPose();
        }
    }

    /**
     * The uniforms of the effects of the plan for the program of the mask. A mask in the space of the form is placed by the view of the
     * form: the view of the particles times the offset of the form from the camera times its linear part; one in the world by where
     * the view stands in the world (the camera plus the inverse of the view).
     */
    private ColorLayerUniformScope maskScope(GlProgram program, Matrix4f formMatrix, Matrix4f particleView, Vector3d camera, ColorBounds bounds, ColorPassPlan plan)
    {
        Vector3f offset = formMatrix.getTranslation(new Vector3f());
        Matrix4f rootView = new Matrix4f(particleView).translate(offset).mul(new Matrix4f(this.emitter.rotation));
        Matrix4d viewToWorld = new Matrix4d().translate(camera.x, camera.y, camera.z).mul(new Matrix4d(particleView).invert());

        return new ColorLayerUniformScope(program, plan, bounds, rootView, () -> viewToWorld);
    }

    /**
     * Queues the draw of the particles in the soft queue, sorted with the other translucent forms. Everything the draw reads is copied now,
     * as in {@link #deferMasked}: it runs later, with the matrices and the fog of this moment.
     *
     * @return whether it was queued (otherwise the caller draws it live)
     */
    private boolean deferRender(ParticleEmitter emitter, VertexFormat format, Supplier<GlProgram> shader, ColorPassPlan colors, ColorBounds bounds, boolean adjust,
        boolean post, FormRenderingContext context, boolean held)
    {
        if (!BBSModClient.getSoftTransparency().getGate().canDefer(context.ui, context.isPicking()))
        {
            return false;
        }

        PoseStack stack = SoftFlatDraw.copyOf(context.stack);
        Vector3d camera = new Vector3d(context.camera.position.x, context.camera.position.y, context.camera.position.z);
        Vector3d origin = new Vector3d(emitter.lastGlobal);
        Matrix3f rotation = new Matrix3f(emitter.rotation);
        float yaw = emitter.cYaw;
        float pitch = emitter.cPitch;
        Vector3d eye = new Vector3d(emitter.cX, emitter.cY, emitter.cZ);
        int overlay = context.overlay;
        float transition = context.getTransition();
        float alpha = new Color().set(context.color).a;

        return SoftFlatDraw.tryDeferTranslucent(alpha, context.ui, context.isPicking(), () -> origin.distanceSquared(camera), () ->
        {
            emitter.lastGlobal.set(origin);
            emitter.rotation.set(rotation);
            emitter.cYaw = yaw;
            emitter.cPitch = pitch;
            emitter.cX = eye.x;
            emitter.cY = eye.y;
            emitter.cZ = eye.z;
            emitter.hold = held ? this.stepHold : null;
            emitter.colorAdjust = adjust && this.colorPass.set(colors, bounds) ? this.colorPass : null;

            this.colorPass.suppressRedraws(post);
            this.colorPass.skipVertexSteps(post);

            try
            {
                BBSModClient.getSoftTransparency().getFade().during(FAINTEST, () -> emitter.render(format, shader, stack, overlay, transition));
            }
            finally
            {
                emitter.hold = null;
                emitter.colorAdjust = null;
            }
        });
    }

    /**
     * Under a shader pack, queues the draw of the particles with the colour effects read inside each particle: it runs after the pack
     * composed the frame, with the program of ours, over what the pack drew (the same shapes, with the effect where the pack had the
     * centre mode). Everything the draw reads is copied now: it runs later, with the matrices and the fog of this moment.
     */
    private void deferMasked(ParticleEmitter emitter, GlProgram masked, ColorPassPlan colors, ColorBounds bounds, Matrix4f formMatrix, Matrix4f particleView, FormRenderingContext context, boolean held)
    {
        PoseStack stack = SoftFlatDraw.copyOf(context.stack);
        Matrix4f form = new Matrix4f(formMatrix);
        Matrix4f view = new Matrix4f(particleView);
        Vector3d camera = new Vector3d(context.camera.position.x, context.camera.position.y, context.camera.position.z);
        Vector3d origin = new Vector3d(emitter.lastGlobal);
        Matrix3f rotation = new Matrix3f(emitter.rotation);
        float yaw = emitter.cYaw;
        float pitch = emitter.cPitch;
        Vector3d eye = new Vector3d(emitter.cX, emitter.cY, emitter.cZ);
        int overlay = context.overlay;
        float transition = context.getTransition();

        SoftFlatDraw.deferPostComposite(context.ui, context.isPicking(), true, () -> origin.distanceSquared(camera), () ->
        {
            emitter.lastGlobal.set(origin);
            emitter.rotation.set(rotation);
            emitter.cYaw = yaw;
            emitter.cPitch = pitch;
            emitter.cX = eye.x;
            emitter.cY = eye.y;
            emitter.cZ = eye.z;

            /* The quads are the ones the pack drew, so the depth test is pulled toward the camera a little, or it would stipple */
            GlStateManager._enablePolygonOffset();
            DepthConvention.polygonOffset(-1F, -1F);

            this.colorPass.set(colors, bounds);
            this.colorPass.suppressRedraws(false);
            this.colorPass.skipVertexSteps(false);
            this.colorPass.useShader(masked, BBSShaders.vanilla(PARTICLE_PIPELINE), (plan) -> this.maskScope(masked, form, view, camera, bounds, plan));

            this.colorPass.setPost(1);
            emitter.postMode = 1;

            emitter.hold = held ? this.stepHold : null;
            emitter.colorAdjust = this.colorPass;

            try (ColorLayerUniformScope layers = this.maskScope(masked, form, view, camera, bounds, this.colorPass.shaderPlan()))
            {
                emitter.render(DefaultVertexFormat.PARTICLE, () -> masked, stack, overlay, transition);

                /* A multiplication cannot light up a dark texel: what it leaves short is added in one more pass (the setting turns it off) */
                if (BBSSettings.particleMaskAdditivePass.get() && this.colorPass.needsAdditive())
                {
                    this.colorPass.setPost(2);
                    this.colorPass.suppressRedraws(true);
                    emitter.postMode = 2;

                    emitter.render(DefaultVertexFormat.PARTICLE, () -> masked, stack, overlay, transition);
                }
            }
            finally
            {
                emitter.hold = null;
                emitter.colorAdjust = null;
                emitter.postMode = 0;
                this.colorPass.setPost(0);
                this.colorPass.clearShader();

                GlStateManager._polygonOffset(0F, 0F);
                GlStateManager._disablePolygonOffset();
            }
        });
    }

    /**
     * Queues the glint of the particles to run after the pack composed the frame, with the own program of the glint. Everything it reads
     * is copied now, as in {@link #deferMasked}.
     *
     * @return whether it was queued (otherwise the caller draws it live)
     */
    private boolean deferGlint(ParticleEmitter emitter, GlintTable glint, float opacity, Matrix4f particleView, FormRenderingContext context, boolean held)
    {
        PoseStack stack = SoftFlatDraw.copyOf(context.stack);
        Vector3d camera = new Vector3d(context.camera.position.x, context.camera.position.y, context.camera.position.z);
        Matrix4f viewToWorld = new Matrix4f()
            .translate(wrap(camera.x), wrap(camera.y), wrap(camera.z))
            .mul(new Matrix4f(particleView).invert());
        Vector3d origin = new Vector3d(emitter.lastGlobal);
        Matrix3f rotation = new Matrix3f(emitter.rotation);
        float yaw = emitter.cYaw;
        float pitch = emitter.cPitch;
        Vector3d eye = new Vector3d(emitter.cX, emitter.cY, emitter.cZ);
        int overlay = context.overlay;
        float transition = context.getTransition();

        return SoftFlatDraw.deferPostComposite(context.ui, context.isPicking(), true, () -> origin.distanceSquared(camera), () ->
        {
            emitter.lastGlobal.set(origin);
            emitter.rotation.set(rotation);
            emitter.cYaw = yaw;
            emitter.cPitch = pitch;
            emitter.cX = eye.x;
            emitter.cY = eye.y;
            emitter.cZ = eye.z;
            emitter.hold = held ? this.stepHold : null;
            emitter.colorAdjust = null;
            emitter.glintPass = true;

            GlStateManager._enablePolygonOffset();
            DepthConvention.polygonOffset(-1F, -1F);

            try
            {
                GlintModelPass.forcingOwnProgram(() -> GlintModelPass.supportingExplicitUv(() -> GlintModelPass.withViewToForm(viewToWorld, () -> GlintModelPass.render(glint, opacity, GlintFamily.ENTITY, null, stack, emitter.textureId(), LightTexture.FULL_BRIGHT,
                    (program, tint, light) -> emitter.render(BBSShaders.formatOf(program.get()), program, stack, overlay, transition)))));
            }
            finally
            {
                emitter.glintPass = false;
                emitter.hold = null;

                GlStateManager._polygonOffset(0F, 0F);
                GlStateManager._disablePolygonOffset();
            }
        });
    }

    /**
     * The glint over the particles: each layer of the table writes the particles again into the program of the glint, limited by the
     * alpha of the sprite. The pattern is read in the world, so one image covers the whole field of particles and a particle takes the
     * part of it where it is (the Form mapping of the style; the UV mapping gives each sprite its own piece). The camera enters the
     * matrix only by its remainder of a big period, which keeps the numbers small and moves the pattern a little, once, where it wraps.
     * Under a shader pack the program of the pack reads the UV, so each sprite has its own piece.
     */
    private void drawGlint(GlintTable glint, float opacity, Matrix4f particleView, FormRenderingContext context)
    {
        ParticleEmitter emitter = this.emitter;
        Vector3d camera = context.camera.position;
        Matrix4f viewToWorld = new Matrix4f()
            .translate(wrap(camera.x), wrap(camera.y), wrap(camera.z))
            .mul(new Matrix4f(particleView).invert());

        emitter.glintPass = true;

        /* The glint redraws the quads the draw wrote, with another program: with the same depth function they z-fight with themselves, so
         * the test is pulled toward the camera a little (not under a pack, whose layer tests for equal depth) */
        boolean offset = !BBSRendering.isIrisShadersEnabled();

        if (offset)
        {
            GlStateManager._enablePolygonOffset();
            DepthConvention.polygonOffset(-1F, -1F);
        }

        try
        {
            GlintModelPass.supportingExplicitUv(() -> GlintModelPass.withViewToForm(viewToWorld, () -> GlintModelPass.render(glint, opacity, GlintFamily.ENTITY, null, context.stack, emitter.textureId(), LightTexture.FULL_BRIGHT,
                (program, tint, light) -> emitter.render(BBSShaders.formatOf(program.get()), program, context.stack, context.overlay, context.getTransition()))));
        }
        finally
        {
            emitter.glintPass = false;

            if (offset)
            {
                GlStateManager._polygonOffset(0F, 0F);
                GlStateManager._disablePolygonOffset();
            }
        }
    }

    /** The remainder of a coordinate by the period the pattern is put back on, in blocks. */
    private static float wrap(double coordinate)
    {
        return (float) (coordinate - GLINT_PERIOD * Math.floor(coordinate / GLINT_PERIOD));
    }

    private void updateTexture(float transition)
    {
        if (this.emitter != null)
        {
            this.emitter.texture = this.form.texture.get();
        }
    }

    @Override
    public void tick(IEntity entity)
    {
        this.ensureEmitter(entity.getWorld(), 0F);

        if (this.emitter != null)
        {
            /* Rewind the emitter if it was paused and resumed in order to make
             * particle effects with once emitter */
            if (this.restart)
            {
                this.emitter.stop();
                this.emitter.start();

                this.restart = false;
            }

            this.emitter.update();
        }
    }
}
