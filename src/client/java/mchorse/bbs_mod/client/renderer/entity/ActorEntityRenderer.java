package mchorse.bbs_mod.client.renderer.entity;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.render.vanilla.ArmorRenderer;
import mchorse.bbs_mod.effects.color.render.ColorReplayView;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.ActorReplayPresentation;
import mchorse.bbs_mod.film.FilmReplayPlaces;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.modifiers.motion.LiveMotion;
import mchorse.bbs_mod.modifiers.motion.MotionBakes;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.Dilation;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.model.ArmorEntityModel;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EntityPose;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

public class ActorEntityRenderer extends EntityRenderer<ActorEntity, ActorEntityRenderer.ActorEntityRenderState>
{
    public static ArmorRenderer armorRenderer;

    public ActorEntityRenderer(EntityRendererFactory.Context ctx)
    {
        super(ctx);

        /* Private copies: the renderer moves and scales the parts, which must never reach the armor of vanilla players. */
        armorRenderer = new ArmorRenderer(
            new ArmorEntityModel(TexturedModelData.of(ArmorEntityModel.getModelData(new Dilation(0.5F)), 64, 32).createModel()),
            new ArmorEntityModel(TexturedModelData.of(ArmorEntityModel.getModelData(new Dilation(1F)), 64, 32).createModel()),
            ctx.getModelManager()
        );

        this.shadowRadius = 0.5F;
    }

    @Override
    public ActorEntityRenderState createRenderState()
    {
        return new ActorEntityRenderState();
    }

    @Override
    public void updateRenderState(ActorEntity livingEntity, ActorEntityRenderState state, float tickDelta)
    {
        super.updateRenderState(livingEntity, state, tickDelta);

        state.form = livingEntity.getForm();
        state.actor = livingEntity;
        state.entity = livingEntity.getEntity();
        state.bodyYaw = MathHelper.lerpAngleDegrees(tickDelta, livingEntity.prevBodyYaw, livingEntity.bodyYaw);
        state.deathTime = livingEntity.deathTime;
        state.pose = livingEntity.getPose();
        state.overlay = OverlayTexture.DEFAULT_UV;
        state.tickDelta = tickDelta;
        state.visible = !livingEntity.isInvisible();
    }

    @Override
    public void render(ActorEntityRenderState state, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light)
    {
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);

        try
        {
            /* Iris may enter entity rendering with depth testing disabled; immediate meshes need it to write shadows. */
            RenderSystem.enableDepthTest();
            FilmReplayPlaces places = FilmReplayPlaces.ofActor(state.actor == null ? -1 : state.actor.getId(), state.tickDelta);

            if (places == null)
            {
                this.renderActor(state, matrices, vertexConsumers, light);
            }
            else
            {
                /* What follows a replay of the film (a rope, a color mask) finds it from an actor too */
                int packed = light;

                ColorReplayView.during(places, () -> this.renderActor(state, matrices, vertexConsumers, packed));
            }
        }
        finally
        {
            if (depth)
            {
                RenderSystem.enableDepthTest();
            }
            else
            {
                RenderSystem.disableDepthTest();
            }
        }
    }

    private void renderActor(ActorEntityRenderState state, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light)
    {
        if (state.actor != null && ActorReplayPresentation.render(state.actor, matrices, vertexConsumers, state.tickDelta))
        {
            return;
        }

        matrices.push();

        Matrix4f place = new Matrix4f(matrices.peek().getPositionMatrix());

        this.setupTransforms(state, matrices);

        RenderSystem.enableBlend();

        if (state.form != null)
        {
            if (state.actor != null)
            {
                LiveMotion.begin(state.form, state.actor, state.tickDelta, matrices, place);
            }

            try
            {
                FormUtilsClient.render(state.form, new FormRenderingContext()
                    .set(FormRenderType.ENTITY, state.entity, matrices, light, state.overlay, state.tickDelta)
                    .camera(MinecraftClient.getInstance().gameRenderer.getCamera()));
            }
            finally
            {
                MotionBakes.end(state.form);
            }
        }

        RenderSystem.disableBlend();

        matrices.pop();

        super.render(state, matrices, vertexConsumers, light);
    }

    @Override
    public boolean shouldRender(ActorEntity entity, Frustum frustum, double x, double y, double z)
    {
        /* Replay anchors can lie outside the network entity's bounding box. */
        return ActorReplayPresentation.find(entity, 0F) != null || super.shouldRender(entity, frustum, x, y, z);
    }

    @Override
    protected float getShadowRadius(ActorEntityRenderState state)
    {
        return state.actor != null && ActorReplayPresentation.find(state.actor, state.tickDelta) != null
            ? 0F : super.getShadowRadius(state);
    }

    /** The animation controller of a rig plays its own fall. */
    private boolean fallsByItself(Form form)
    {
        if (form == null || !(FormUtilsClient.getRenderer(form) instanceof ModelFormRenderer renderer))
        {
            return false;
        }

        ModelInstance model = renderer.getModel();

        return model != null && model.getAnimationController() != null;
    }

    protected void setupTransforms(ActorEntityRenderState state, MatrixStack matrices)
    {
        if (state.pose != EntityPose.SLEEPING)
        {
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-state.bodyYaw));
        }

        if (state.deathTime > 0 && !this.fallsByItself(state.form))
        {
            float deathAngle = (state.deathTime + state.tickDelta - 1F) / 20F * 1.6F;

            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(Math.min(MathHelper.sqrt(deathAngle), 1F) * 90F));
        }
    }

    public static class ActorEntityRenderState extends EntityRenderState
    {
        public ActorEntity actor;
        public Form form;
        public IEntity entity;
        public float bodyYaw;
        public float deathTime;
        public EntityPose pose;
        public int overlay;
        public float tickDelta;
        public boolean visible;
    }
}
