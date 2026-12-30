package mchorse.bbs_mod.client.renderer.entity;

import mchorse.bbs_mod.client.BBSRendering;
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
import mchorse.bbs_mod.graphics.WorldRenderScope;
import mchorse.bbs_mod.modifiers.motion.LiveMotion;
import mchorse.bbs_mod.modifiers.motion.MotionBakes;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EntityPose;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlStateManager;

public class ActorEntityRenderer extends EntityRenderer<ActorEntity, ActorEntityRenderer.ActorEntityRenderState>
{
    public static ArmorRenderer armorRenderer;

    public ActorEntityRenderer(EntityRendererFactory.Context ctx)
    {
        super(ctx);

        /* Private copies: the renderer moves and scales the parts, which must never reach the armor of vanilla players. */
        armorRenderer = new ArmorRenderer(EntityModelLayers.ARMOR_STAND_EQUIPMENT.map(layer -> new BipedEntityModel<>(ctx.getPart(layer))));

        this.shadowRadius = 0.5F;
    }

    @Override
    public ActorEntityRenderState createRenderState()
    {
        return new ActorEntityRenderState();
    }

    public ActorEntityRenderState createShadowState(ActorEntity entity, float radius, float opacity, float tickDelta)
    {
        ActorEntityRenderState state = this.createRenderState();
        this.updateRenderState(entity, state, tickDelta);
        state.customShadowRadius = radius;
        state.customShadowOpacity = opacity;
        this.updateShadow(entity, state);
        return state;
    }

    @Override
    protected float getShadowRadius(ActorEntityRenderState state)
    {
        if ((state.actor != null && ActorReplayPresentation.find(state.actor, state.tickDelta) != null) || BBSRendering.isIrisShadersEnabled() && !BBSRendering.isRenderingIsolatedContent())
        {
            return 0F;
        }

        return state.customShadowRadius >= 0F ? state.customShadowRadius : super.getShadowRadius(state);
    }

    @Override
    protected float getShadowOpacity(ActorEntityRenderState state)
    {
        return state.customShadowOpacity;
    }

    @Override
    public void updateRenderState(ActorEntity livingEntity, ActorEntityRenderState state, float tickDelta)
    {
        super.updateRenderState(livingEntity, state, tickDelta);

        state.actor = livingEntity;
        state.form = livingEntity.getForm();
        state.entity = livingEntity.getWrappingEntity();
        state.bodyYaw = MathHelper.lerpAngleDegrees(tickDelta, livingEntity.lastBodyYaw, livingEntity.bodyYaw);
        state.deathTime = livingEntity.deathTime;
        state.pose = livingEntity.getPose();
        state.overlay = OverlayTexture.DEFAULT_UV;
        state.tickDelta = tickDelta;
        state.visible = !livingEntity.isInvisible();
    }

    @Override
    public void render(ActorEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue renderCommandQueue, CameraRenderState cameraRenderState)
    {
        try (WorldRenderScope scope = new WorldRenderScope())
        {
            if (state.actor != null && ActorReplayPresentation.render(state.actor, matrices, FormUtilsClient.getProvider(), state.tickDelta))
            {
                return;
            }

            matrices.push();

            Matrix4f place = new Matrix4f(matrices.peek().getPositionMatrix());

            this.setupTransforms(state, matrices);

            GlStateManager._enableBlend();
            GlStateManager._enableDepthTest();

            if (state.form != null)
            {
                FormRenderingContext formContext = new FormRenderingContext()
                    .set(FormRenderType.ENTITY, state.entity, matrices, cameraRenderState.blockPos != null ? WorldRenderer.getLightmapCoordinates(MinecraftClient.getInstance().world, cameraRenderState.blockPos) : 0xF000F0, state.overlay, state.tickDelta)
                    .camera(MinecraftClient.getInstance().gameRenderer.getCamera());
                FilmReplayPlaces places = FilmReplayPlaces.ofActor(state.actor == null ? -1 : state.actor.getId(), state.tickDelta);

                if (state.actor != null)
                {
                    LiveMotion.begin(state.form, state.actor, state.tickDelta, matrices, place);
                }

                try
                {
                    if (places == null)
                    {
                        FormUtilsClient.render(state.form, formContext);
                    }
                    else
                    {
                        /* What follows a replay of the film (a rope, a color mask) finds it from an actor too */
                        ColorReplayView.during(places, () -> FormUtilsClient.render(state.form, formContext));
                    }
                }
                finally
                {
                    MotionBakes.end(state.form);
                }
            }

            GlStateManager._disableDepthTest();
            GlStateManager._disableBlend();

            matrices.pop();

            super.render(state, matrices, renderCommandQueue, cameraRenderState);

        }
    }

    @Override
    public boolean shouldRender(ActorEntity entity, Frustum frustum, double x, double y, double z)
    {
        /* Replay anchors can lie outside the network entity's bounding box. */
        return ActorReplayPresentation.find(entity, 0F) != null || super.shouldRender(entity, frustum, x, y, z);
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
        public float customShadowRadius = -1F;
        public float customShadowOpacity = 1F;
    }
}
