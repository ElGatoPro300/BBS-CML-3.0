package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.ITickable;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.FluidForm;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidParameters;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidRipple;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidSurface;
import mchorse.bbs_mod.forms.renderers.fluid.FluidContacts;
import mchorse.bbs_mod.forms.renderers.fluid.FluidLiveManager;
import mchorse.bbs_mod.forms.renderers.fluid.FluidMeshRenderer;
import mchorse.bbs_mod.forms.renderers.fluid.FluidRuntime;
import mchorse.bbs_mod.forms.renderers.fluid.FluidWorldSampler;
import mchorse.bbs_mod.forms.renderers.utils.AverageColors;
import mchorse.bbs_mod.graphics.BbsRenderPipelines;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.platform.WorldLights;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/** A bounded mesh consumer; drawing cannot add impulses or advance the fluid clock. */
public class FluidFormRenderer extends FormRenderer<FluidForm> implements ITickable
{
    private static final class LiveOwnerState
    {
        final FluidRuntime runtime = new FluidRuntime();
        boolean placed;
        private final Matrix4f surface = new Matrix4f();
        private final Matrix4f previous = new Matrix4f();
        private FluidParameters parameters;
        private float sensitivity;
        private boolean enabled;
        private long seen = Long.MIN_VALUE;
        private long updated = Long.MIN_VALUE;

        void usePlacement()
        {
            this.placed = true;
            this.seen = Long.MIN_VALUE;
            this.updated = Long.MIN_VALUE;

            if (this.parameters != null)
            {
                this.runtime.live(this.parameters).clear();
            }
        }

        void observe(Matrix4f matrix, FluidParameters parameters, float sensitivity, boolean enabled, long tick)
        {
            this.surface.set(matrix);

            if (this.seen == Long.MIN_VALUE)
            {
                this.previous.set(matrix);
            }

            this.parameters = parameters;
            this.sensitivity = sensitivity;
            this.enabled = enabled && parameters.mode() != 2;
            this.seen = tick;
        }

        void step(IEntity owner, long tick)
        {
            if (this.parameters == null || this.updated == tick || tick - this.seen > 5L)
            {
                return;
            }

            if (this.updated != Long.MIN_VALUE && (tick < this.updated || tick - this.updated > 5L))
            {
                this.runtime.live(this.parameters).clear();
                this.previous.set(this.surface);
            }

            this.updated = tick;

            if (this.enabled)
            {
                FluidWorldSampler.sample(owner, this.surface, this.previous, this.parameters, this.sensitivity, this.runtime);
                this.runtime.live(this.parameters).step(this.parameters.damping());
            }
            else
            {
                this.runtime.live(this.parameters).clear();
            }

            this.previous.set(this.surface);
        }
    }

    private final Map<IEntity, LiveOwnerState> owners = new WeakHashMap<>();
    private final FluidRuntime thumbnail = new FluidRuntime();

    public FluidFormRenderer(FluidForm form)
    {
        super(form);

        BBSModClient.getLiveFluids().register(this);
    }

    @Override
    public void tick(IEntity entity)
    {
        this.observe(entity, FluidContacts.owner(entity), null);
    }

    private FluidRuntime observe(IEntity entity, BaseFilmController owner, Matrix4f placement)
    {
        FluidLiveManager liveFluids = BBSModClient.getLiveFluids();
        LiveOwnerState state = this.owners.computeIfAbsent(entity, (key) -> new LiveOwnerState());

        if (placement != null && !state.placed)
        {
            state.usePlacement();
        }

        if (entity.getWorld() != null && (placement != null || !state.placed))
        {
            Matrix4f matrix = placement == null
                ? FluidContacts.surfaceMatrix(entity, owner, this.createTransform().createMatrix()) : placement;

            state.observe(
                matrix,
                this.form.parameters(),
                this.form.sensitivity.get(),
                this.form.interactions.get(),
                liveFluids.tickCount()
            );
            liveFluids.register(this);
        }

        return state.runtime;
    }

    public void stepWorld(long tick)
    {
        this.owners.forEach((entity, state) ->
        {
            if (entity.getWorld() != null)
            {
                state.step(entity, tick);
            }
        });
    }

    public void clearWorld()
    {
        this.owners.clear();
    }

    public FluidSurface prepare(FormRenderingContext context)
    {
        BaseFilmController owner = FluidContacts.owner(context.entity);
        FluidRuntime runtime = context.entity == null ? this.thumbnail : this.observe(
            context.entity,
            owner,
            BBSModClient.getLiveFluids().blockSurface(context.entity, context.stack)
        );
        float tick = Float.isFinite(context.animationTick) ? context.animationTick + context.transition
            : Float.isFinite(context.previewTick) ? context.previewTick
            : context.entity == null ? 0F : context.entity.getAge() + context.transition;
        List<FluidRipple> contacts = List.of();

        if (owner != null)
        {
            float filmTick = owner.getTick() + context.transition;

            if (!Float.isFinite(context.animationTick))
            {
                for (Map.Entry<Integer, IEntity> entry : owner.getEntities().entrySet())
                {
                    if (entry.getValue() == context.entity)
                    {
                        tick = owner.film.replays.getList().get(entry.getKey()).getTick(owner.getTick()) + context.transition;
                        break;
                    }
                }
            }

            contacts = FluidContacts.film(
                this.form,
                context.entity,
                owner,
                FluidContacts.surfaceMatrix(context.entity, owner, this.createTransform().createMatrix()),
                filmTick
            );
            /* Replay contacts use global film time, including when the fluid replay loops. */
            float offset = filmTick - tick;

            if (offset != 0F)
            {
                contacts = contacts.stream().map((ripple) -> new FluidRipple(
                    ripple.x(),
                    ripple.z(),
                    ripple.tick() - offset,
                    ripple.radius(),
                    ripple.strength()
                )).toList();
            }
        }

        return runtime.evaluate(
            this.form.parameters(),
            tick,
            contacts,
            context.entity != null && this.form.interactions.get() && this.form.parameters().mode() != 2
        );
    }

    @Override
    public int faceCount()
    {
        int segments = this.form.parameters().segments();

        return segments * segments;
    }

    @Override
    public int averageColor()
    {
        return AverageColors.texture(this.form.texture.get(), this.form.color.get());
    }

    @Override
    protected void measureShape(String bone, Matrix4f root, List<GeometryPiece.Part> out)
    {
        FluidParameters p = this.form.parameters();
        float r = p.radius();
        float x = p.width() * 0.5F;
        float z = p.depth() * 0.5F;
        float waves = p.amplitude();

        DrawnParts.add(out, bone, p.mode() == 2 ? new ColorBounds(-r, -r, -r, r, r, r) : new ColorBounds(-x, -waves, -z, x, waves, z), root);
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        FluidSurface surface = this.prepare(context);
        Supplier<GpuProgram> shader;

        if (context.isPicking())
        {
            this.setupTarget(context, BBSPrograms.getPickerBillboardProgram());
            shader = BBSPrograms::getPickerBillboardProgram;
        }
        else
        {
            shader = BBSShaders.vanilla(this.form.parameters().mode() == 2
                ? BbsRenderPipelines.ENTITY_TRANSLUCENT_CULL
                : BbsRenderPipelines.ENTITY_TRANSLUCENT);
        }

        int light = context.isPicking() ? context.getPickingIndex() : context.light;

        this.draw(surface, context.stack, shader, context.overlay, light, context.color, context.isPicking(), context.ui);
    }

    @Override
    protected void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        PoseStack stack = new PoseStack();

        stack.pushPose();

        /* Only the picture has lights of its own: in the world the fluid takes the ones of the others */
        try (RenderPassState state = new RenderPassState())
        {
            WorldLights.entity();
            MatrixStackUtils.multiply(stack, ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2));
            FluidParameters p = this.form.parameters();
            float size = p.mode() == 2 ? p.radius() * 2F : Math.max(p.width(), p.depth());
            float scale = 1.4F / size;

            stack.translate(0F, 0.8F, 0F);
            stack.scale(scale, scale, scale);
            stack.mulPose(Axis.XP.rotationDegrees(25F));
            this.draw(
                this.thumbnail.evaluate(p, 0F, List.of()),
                stack,
                RenderBackend::entityShader,
                OverlayTexture.NO_OVERLAY,
                LightTexture.FULL_BRIGHT,
                0xffffffff,
                false,
                true
            );
        }
        finally
        {
            stack.popPose();
        }
    }

    private void draw(
        FluidSurface surface,
        PoseStack stack,
        Supplier<GpuProgram> shader,
        int overlay,
        int light,
        int tint,
        boolean picking,
        boolean ui
    )
    {
        Color color = this.form.color.get().copy();
        color.mul(tint);
        boolean sphere = this.form.parameters().mode() == 2;
        Link texture = this.form.texture.get();

        if (SoftFlatDraw.hiddenBody(color.a, ui, picking))
        {
            return;
        }

        /* A fluid is translucent through its texture whatever its alpha: it is queued with the other translucent forms and drawn back to front with them.
         * A shadow bake draws at once: queued, its draw would run later in the main pass with the matrices of the bake */
        if (!picking && !BBSRendering.isExternalShadowPass() && BBSModClient.getSoftTransparency().getGate().canDefer(ui, false))
        {
            FluidSurface snapshot = new FluidSurface();
            PoseStack held = SoftFlatDraw.copyOf(stack);

            /* The runtime evaluates into the same surface every frame, so the queued draw keeps a copy of its own */
            snapshot.copyFrom(surface);

            if (SoftFlatDraw.tryDeferTranslucent(color.a, ui, false, () -> SoftFlatDraw.eyeDistanceSq(held),
                () -> FluidMeshRenderer.draw(snapshot, held, shader, overlay, light, texture, color, sphere, false, true)))
            {
                FormUtilsClient.getProvider().foresee(() -> FluidMeshRenderer.trace(snapshot, held));

                return;
            }
        }

        FluidMeshRenderer.draw(surface, stack, shader, overlay, light, texture, color, sphere, picking);
    }
}
