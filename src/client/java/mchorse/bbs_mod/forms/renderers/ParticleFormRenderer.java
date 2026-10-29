package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.ColorLayerUniformScope;
import mchorse.bbs_mod.effects.color.render.ColorModifierPlans;
import mchorse.bbs_mod.effects.color.render.ParticleColorPass;
import mchorse.bbs_mod.forms.ITickable;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.ParticleForm;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.step.ParticleStepClock;
import mchorse.bbs_mod.particles.ParticleScheme;
import mchorse.bbs_mod.particles.emitter.ParticleEmitter;
import mchorse.bbs_mod.particles.emitter.ParticleStepHold;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.world.World;

import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.function.Supplier;

public class ParticleFormRenderer extends FormRenderer<ParticleForm> implements ITickable
{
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
            MatrixStack stack = context.batcher.getContext().getMatrices();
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

            GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;

            gameRenderer.getLightmapTextureManager().enable();
            gameRenderer.getOverlayTexture().setupOverlayColor();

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
                Supplier<ShaderProgram> shader = shadersEnabled
                    ? this.getShader(context, GameRenderer::getRenderTypeEntityTranslucentProgram, BBSShaders::getPickerBillboardProgram)
                    : this.getShader(context, GameRenderer::getParticleProgram, BBSShaders::getPickerParticlesProgram);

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
                ColorPassPlan colors = context.isPicking() ? ColorPassPlan.EMPTY : ColorModifierPlans.planOf(this.form);

                float half = this.form.hitboxWidth.get() / 2F;
                ColorBounds bounds = new ColorBounds(-half, 0D, -half, half, this.form.hitboxHeight.get(), half);

                emitter.colorAdjust = this.colorPass.set(colors, bounds) ? this.colorPass : null;

                /* A mask that asks to be read inside each particle needs a shader that reads it at the fragment: a program of ours,
                 * only without a shader pack (the pack draws the particles with its own program, which keeps the centre mode) */
                ShaderProgram masked = BBSShaders.getParticleMaskProgram();
                boolean gpu = emitter.colorAdjust != null && !shadersEnabled && !context.isPicking() && masked != null
                    && this.colorPass.wantsShader() && ColorLayerUniformScope.supports(masked.getGlRef());

                try (ColorLayerUniformScope layers = gpu ? this.maskScope(masked, matrix, particleView, context, bounds) : null)
                {
                    if (gpu)
                    {
                        this.colorPass.useShader(true);
                        emitter.redrawProgram = shader;
                    }

                    emitter.render(format, gpu ? () -> masked : shader, context.stack, context.overlay, context.getTransition());
                }
                finally
                {
                    emitter.hold = null;
                    emitter.colorAdjust = null;
                    emitter.redrawProgram = null;
                    this.colorPass.useShader(false);
                }
            }

            context.stack.pop();

            gameRenderer.getLightmapTextureManager().disable();
            gameRenderer.getOverlayTexture().teardownOverlayColor();
        }
    }

    /**
     * The uniforms of the effects of the plan for the program of the mask. A mask in the space of the form is placed by the view of the
     * form: the view of the particles times the offset of the form from the camera times its linear part; one in the world by where
     * the view stands in the world (the camera plus the inverse of the view).
     */
    private ColorLayerUniformScope maskScope(ShaderProgram program, Matrix4f formMatrix, Matrix4f particleView, FormRenderingContext context, ColorBounds bounds)
    {
        Vector3f offset = formMatrix.getTranslation(new Vector3f());
        Matrix4f rootView = new Matrix4f(particleView).translate(offset).mul(new Matrix4f(this.emitter.rotation));
        Matrix4d viewToWorld = new Matrix4d().translate(context.camera.position.x, context.camera.position.y, context.camera.position.z).mul(new Matrix4d(particleView).invert());

        return new ColorLayerUniformScope(program.getGlRef(), this.colorPass.shaderPlan(), bounds, rootView, () -> viewToWorld);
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
