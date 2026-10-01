package mchorse.bbs_mod.client.renderer.entity;

import mchorse.bbs_mod.cubic.render.vanilla.ArmorRenderer;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.model.ArmorEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EntityPose;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

import com.mojang.blaze3d.systems.RenderSystem;

public class ActorEntityRenderer extends EntityRenderer<ActorEntity, ActorEntityRenderer.ActorEntityRenderState>
{
    public static ArmorRenderer armorRenderer;

    public ActorEntityRenderer(EntityRendererFactory.Context ctx)
    {
        super(ctx);

        armorRenderer = new ArmorRenderer(
            new ArmorEntityModel(ctx.getPart(EntityModelLayers.PLAYER_INNER_ARMOR)),
            new ArmorEntityModel(ctx.getPart(EntityModelLayers.PLAYER_OUTER_ARMOR)),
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
        matrices.push();

        this.setupTransforms(state, matrices);

        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();

        if (state.form != null)
        {
            FormUtilsClient.render(state.form, new FormRenderingContext()
                .set(FormRenderType.ENTITY, state.entity, matrices, light, state.overlay, state.tickDelta)
                .camera(MinecraftClient.getInstance().gameRenderer.getCamera()));
        }

        RenderSystem.disableDepthTest();
        RenderSystem.disableBlend();

        matrices.pop();

        super.render(state, matrices, vertexConsumers, light);
    }

    protected void setupTransforms(ActorEntityRenderState state, MatrixStack matrices)
    {
        if (state.pose != EntityPose.SLEEPING)
        {
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-state.bodyYaw));
        }

        if (state.deathTime > 0)
        {
            float deathAngle = (state.deathTime + state.tickDelta - 1F) / 20F * 1.6F;

            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(Math.min(MathHelper.sqrt(deathAngle), 1F) * 90F));
        }
    }

    public static class ActorEntityRenderState extends EntityRenderState
    {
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
