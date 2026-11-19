package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.FormColorDraw;
import mchorse.bbs_mod.forms.ITickable;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.ParticleForm;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.particles.ParticleScheme;
import mchorse.bbs_mod.particles.emitter.ParticleEmitter;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;

public class ParticleFormRenderer extends FormRenderer<ParticleForm> implements ITickable
{
    private static final RenderPipeline PARTICLE_PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/particle"))
            .withVertexShader(Identifier.of("minecraft", "core/particle"))
            .withFragmentShader(Identifier.of("minecraft", "core/particle"))
            .withSampler("Sampler0")
            .withSampler("Sampler2")
            .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR_LIGHT, VertexFormat.DrawMode.TRIANGLES)
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
            .withDepthWrite(true)
            .withCull(false)
            .build()
    );

    private static final RenderPipeline PARTICLE_SHADERS_PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_LIGHTING_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/particle_shaders"))
            .withVertexShader(Identifier.of("minecraft", "core/rendertype_entity_translucent"))
            .withFragmentShader(Identifier.of("minecraft", "core/rendertype_entity_translucent"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.TRIANGLES)
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
            .withDepthWrite(true)
            .withCull(false)
            .build()
    );

    private static RenderLayer particleLayer;
    private static RenderLayer particleShadersLayer;
    private static RenderLayer pickerParticleLayer;
    private static RenderLayer pickerBillboardLayer;

    public static RenderLayer getParticleLayer(boolean shadersEnabled, boolean picking)
    {
        if (picking)
        {
            if (shadersEnabled)
            {
                if (pickerBillboardLayer == null)
                {
                    pickerBillboardLayer = RenderLayer.of(BBSMod.MOD_ID + "_picker_billboard",
                        RenderSetup.builder(BBSShaders.pickerBillboardPipeline).translucent().build());
                }

                return pickerBillboardLayer;
            }

            if (pickerParticleLayer == null)
            {
                pickerParticleLayer = RenderLayer.of(BBSMod.MOD_ID + "_picker_particle",
                    RenderSetup.builder(BBSShaders.pickerParticlesPipeline).translucent().build());
            }

            return pickerParticleLayer;
        }

        if (shadersEnabled)
        {
            if (particleShadersLayer == null)
            {
                particleShadersLayer = RenderLayer.of(BBSMod.MOD_ID + "_particle_shaders",
                    RenderSetup.builder(PARTICLE_SHADERS_PIPELINE).translucent().build());
            }

            return particleShadersLayer;
        }

        if (particleLayer == null)
        {
            particleLayer = RenderLayer.of(BBSMod.MOD_ID + "_particle",
                RenderSetup.builder(PARTICLE_PIPELINE).translucent().build());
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

    public void ensureEmitter(World world, float transition)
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
        this.ensureEmitter(MinecraftClient.getInstance().world, context.getTransition());

        ParticleEmitter emitter = this.emitter;

        if (emitter != null)
        {
            MatrixStack stack = new MatrixStack();
            int scale = (y2 - y1) / 2;

            stack.push();
            stack.translate((x2 + x1) / 2, (y2 + y1) / 2, 40);
            MatrixStackUtils.scaleStack(stack, scale, scale, scale);

            this.updateTexture(context.getTransition());
            emitter.lastGlobal.set(new Vector3f(0, 0, 0));
            emitter.rotation.identity();
            emitter.renderUI(stack, context.getTransition());

            stack.pop();
        }
    }

    @Override
    public void render3D(FormRenderingContext context)
    {
        FormColorDraw colors = new FormColorDraw(this.form.colorEffects.get(), context.stack, context.isPicking());
        this.ensureEmitter(MinecraftClient.getInstance().world, context.transition);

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

            matrix.mul(RenderSystem.getModelViewMatrix());
            matrix.mul(context.stack.peek().getPositionMatrix());

            Vector3d translation = new Vector3d(matrix.getTranslation(Vectors.TEMP_3F));
            translation.add(context.camera.position.x, context.camera.position.y, context.camera.position.z);

            context.stack.push();
            context.stack.loadIdentity();
            Matrix4f particleView = new Matrix4f(InverseView.get()).invert();
            context.stack.multiplyPositionMatrix(new Matrix4f(RenderSystem.getModelViewMatrix()).invert().mul(particleView));

            emitter.lastGlobal.set(translation);
            emitter.rotation.set(matrix);

            if (!BBSRendering.isIrisShadowPass())
            {
                boolean shadersEnabled = BBSRendering.isIrisShadersEnabled();
                VertexFormat format = shadersEnabled ? VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL : VertexFormats.POSITION_TEXTURE_COLOR_LIGHT;

                if (context.isPicking())
                {
                    this.setupTarget(context, shadersEnabled ? BBSShaders.getPickerBillboardProgram() : BBSShaders.getPickerParticlesProgram());
                }

                RenderLayer layer = getParticleLayer(shadersEnabled, context.isPicking());

                emitter.setupCameraProperties(context.camera);
                emitter.render(format, layer, context.stack, context.overlay, context.getTransition());
            }

            context.stack.pop();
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
