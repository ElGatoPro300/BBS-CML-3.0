package mchorse.bbs_mod.client.renderer.entity;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.DeferredWorldDraws;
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

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

public class ActorEntityRenderer extends EntityRenderer<ActorEntity, ActorEntityRenderer.ActorEntityRenderState>
{
    public static ArmorRenderer armorRenderer;

    public ActorEntityRenderer(EntityRendererProvider.Context ctx)
    {
        super(ctx);

        /* Private copies: the renderer moves and scales the parts, which must never reach the armor of vanilla players. */
        armorRenderer = new ArmorRenderer(ModelLayers.ARMOR_STAND_ARMOR.map(layer -> new HumanoidModel<>(ctx.bakeLayer(layer))), ctx.getEquipmentAssets());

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
        this.extractRenderState(entity, state, tickDelta);
        state.customShadowRadius = radius;
        state.customShadowOpacity = opacity;
        this.finalizeRenderState(entity, state);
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
    protected float getShadowStrength(ActorEntityRenderState state)
    {
        return state.customShadowOpacity;
    }

    @Override
    public void extractRenderState(ActorEntity livingEntity, ActorEntityRenderState state, float tickDelta)
    {
        super.extractRenderState(livingEntity, state, tickDelta);

        state.actor = livingEntity;
        state.form = livingEntity.getForm();
        state.entity = livingEntity.getWrappingEntity();
        state.bodyYaw = Mth.rotLerp(tickDelta, livingEntity.yBodyRotO, livingEntity.yBodyRot);
        state.deathTime = livingEntity.deathTime;
        state.pose = livingEntity.getPose();
        state.overlay = OverlayTexture.NO_OVERLAY;
        state.tickDelta = tickDelta;
        state.visible = !livingEntity.isInvisible();
    }

    @Override
    public void submit(ActorEntityRenderState state, PoseStack matrices, SubmitNodeCollector renderCommandQueue, CameraRenderState cameraRenderState)
    {
        if (state.actor != null && ActorReplayPresentation.render(state.actor, matrices, FormUtilsClient.getProvider(), state.tickDelta))
        {
            return;
        }

        int light = cameraRenderState.blockPos != null ? LightCoordsUtil.getLightCoords(Minecraft.getInstance().level, cameraRenderState.blockPos) : 0xF000F0;

        /* Forms draw immediately, which must happen inside the main pass since 26.2. */
        DeferredWorldDraws.run(matrices, (stack) -> this.renderForm(state, stack, light));

        super.submit(state, matrices, renderCommandQueue, cameraRenderState);
    }

    private void renderForm(ActorEntityRenderState state, PoseStack matrices, int light)
    {
        try (WorldRenderScope scope = new WorldRenderScope())
        {
            matrices.pushPose();

            Matrix4f place = new Matrix4f(matrices.last().pose());

            this.setupTransforms(state, matrices);

            GlStateManager._enableBlend(0);
            GlStateManager._enableDepthTest();

            if (state.form != null)
            {
                FormRenderingContext formContext = new FormRenderingContext()
                    .set(FormRenderType.ENTITY, state.entity, matrices, light, state.overlay, state.tickDelta)
                    .camera(Minecraft.getInstance().gameRenderer.mainCamera());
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
            GlStateManager._disableBlend(0);

            matrices.popPose();
        }
    }

    @Override
    public boolean shouldRender(ActorEntity entity, Frustum frustum, double x, double y, double z, float tickDelta)
    {
        /* Replay anchors can lie outside the network entity's bounding box. */
        return ActorReplayPresentation.find(entity, 0F) != null || super.shouldRender(entity, frustum, x, y, z, tickDelta);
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

    protected void setupTransforms(ActorEntityRenderState state, PoseStack matrices)
    {
        if (state.pose != Pose.SLEEPING)
        {
            matrices.rotate(Axis.YP.rotationDegrees(-state.bodyYaw));
        }

        if (state.deathTime > 0 && !this.fallsByItself(state.form))
        {
            float deathAngle = (state.deathTime + state.tickDelta - 1F) / 20F * 1.6F;

            matrices.rotate(Axis.ZP.rotationDegrees(Math.min(Mth.sqrt(deathAngle), 1F) * 90F));
        }
    }

    public static class ActorEntityRenderState extends EntityRenderState
    {
        public ActorEntity actor;
        public Form form;
        public IEntity entity;
        public float bodyYaw;
        public float deathTime;
        public Pose pose;
        public int overlay;
        public float tickDelta;
        public boolean visible;
        public float customShadowRadius = -1F;
        public float customShadowOpacity = 1F;
    }
}
