package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.ITickable;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.forms.particles.VanillaParticleEmitter;
import mchorse.bbs_mod.forms.particles.VanillaParticlePreviewRenderer;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.forms.editors.utils.VanillaParticleIcon;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.MinecraftClient;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3d;

public class VanillaParticleFormRenderer extends FormRenderer<VanillaParticleForm> implements ITickable
{
    public static final Link PARTICLE_PREVIEW = new Link("minecraft", "textures/particle/flame.png");

    private final Vector3d pos = new Vector3d();
    private final Matrix3f rot = new Matrix3f();
    private final VanillaParticleEmitter emitter;
    private final VanillaParticleEmitter previewEmitter;
    private final VanillaParticlePreviewRenderer previewRenderer = new VanillaParticlePreviewRenderer();
    private VanillaParticleIcon icon;
    private String iconKey;
    private Object resourceManager;
    private IEntity worldEntity;

    public VanillaParticleFormRenderer(VanillaParticleForm form)
    {
        super(form);

        this.emitter = new VanillaParticleEmitter(form);
        this.previewEmitter = new VanillaParticleEmitter(form, true);
    }

    @Override
    protected boolean requires3DUIPass()
    {
        return false;
    }

    @Override
    protected void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        ParticleSettings settings = this.form.settings.get();
        String key = settings.particle + "\n" + settings.arguments;
        Object resources = MinecraftClient.getInstance().getResourceManager();

        if (this.icon == null || !key.equals(this.iconKey) || this.resourceManager != resources)
        {
            this.icon = new VanillaParticleIcon(settings);
            this.iconKey = key;
            this.resourceManager = resources;
        }

        this.icon.draw(context, x1 + 2, y1 + 2, Math.max(0, x2 - x1 - 4), Math.max(0, y2 - y1 - 4),
            this.form.colored.get() ? this.form.color.get().getRGBColor() | Colors.A100 : Colors.WHITE);
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        super.render3D(context);

        /* A shadow bake of an addon draws the form at another tick: synchronizing would clear the emitter and rebuild its history at once */
        if (context.isPicking() || BBSRendering.isIrisShadowPass() || BBSRendering.isExternalShadowPass() || context.color != Colors.WHITE)
        {
            return;
        }

        Matrix4f matrix = new Matrix4f(InverseView.get());

        matrix.mul(BBSRendering.getModelViewMatrix());
        matrix.mul(context.posedMatrix());

        Vector3d translation = new Vector3d(matrix.getTranslation(Vectors.TEMP_3F));

        translation.add(context.camera.position.x, context.camera.position.y, context.camera.position.z);
        this.pos.set(translation);
        this.rot.set(matrix);

        if (context.modelRenderer)
        {
            float tick = Float.isNaN(context.previewTick) ? 0F : context.previewTick;
            float transition = tick - (float) Math.floor(tick);

            this.previewEmitter.synchronize(this.pos, this.rot, tick, transition);
            this.previewRenderer.render(this.previewEmitter.getParticles(), context, transition);

            return;
        }

        this.worldEntity = context.entity;
        this.emitter.setOwner(context.entity, context.type == FormRenderType.MODEL_BLOCK);
        this.emitter.synchronize(this.pos, this.rot, context.animationTick, context.getTransition());
    }

    @Override
    public void tick(IEntity entity)
    {
        if (entity == this.worldEntity && entity.getWorld() == MinecraftClient.getInstance().world)
        {
            this.emitter.tick();
        }
    }
}
