package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.FormColorDraw;
import mchorse.bbs_mod.forms.ITickable;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.ParticleForm;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.graphics.PipelineSnippets;
import mchorse.bbs_mod.graphics.RenderPipelineUtils;
import mchorse.bbs_mod.particles.ParticleScheme;
import mchorse.bbs_mod.particles.emitter.ParticleEmitter;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;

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

public class ParticleFormRenderer extends FormRenderer<ParticleForm> implements ITickable
{
    private static final RenderPipeline PARTICLE_PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(PipelineSnippets.MATRICES_FOG)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/particle"))
            .withVertexShader(Identifier.fromNamespaceAndPath("minecraft", "core/particle"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("minecraft", "core/particle"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER2)
            .withVertexBinding(0, DefaultVertexFormat.PARTICLE).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL_OP, true))
            .withCull(false)
            .build()
    );

    private static final RenderPipeline PARTICLE_SHADERS_PIPELINE = RenderPipelines.register(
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

        if (this.emitter != null && !BBSRendering.isIrisShadowPass())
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
        FormColorDraw colors = new FormColorDraw(this.form.colorEffects.get(), context.stack, context.isPicking());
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
            matrix.mul(context.stack.last().pose());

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

                if (context.isPicking())
                {
                    this.setupTarget(context, shadersEnabled ? BBSShaders.getPickerBillboardProgram() : BBSShaders.getPickerParticlesProgram());
                }

                RenderType layer = getParticleLayer(shadersEnabled, context.isPicking());

                emitter.setupCameraProperties(context.camera);
                emitter.render(format, layer, context.stack, context.overlay, context.getTransition());
            }

            context.stack.popPose();
        }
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
