package mchorse.bbs_mod.client.renderer.entity;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.render.vanilla.ArmorRenderer;
import mchorse.bbs_mod.effects.color.render.ColorReplayView;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.ActorReplayPresentation;
import mchorse.bbs_mod.film.FilmReplayPlaces;
import mchorse.bbs_mod.forms.FormUtilsClient;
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
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.ArmorEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

public class ActorEntityRenderer extends EntityRenderer<ActorEntity>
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
    public Identifier getTexture(ActorEntity entity)
    {
        return Identifier.of("minecraft:textures/entity/player/wide/steve.png");
    }

    @Override
    public void render(ActorEntity livingEntity, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light)
    {
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);

        try
        {
            /* Iris may enter entity rendering with depth testing disabled; immediate meshes need it to write shadows. */
            RenderSystem.enableDepthTest();
            FilmReplayPlaces places = FilmReplayPlaces.ofActor(livingEntity.getId(), tickDelta);

            if (places == null)
            {
                this.renderActor(livingEntity, yaw, tickDelta, matrices, vertexConsumers, light);
            }
            else
            {
                /* What follows a replay of the film (a rope, a color mask) finds it from an actor too */
                int packed = light;

                ColorReplayView.during(places, () -> this.renderActor(livingEntity, yaw, tickDelta, matrices, vertexConsumers, packed));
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

    private void renderActor(ActorEntity livingEntity, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light)
    {
        if (ActorReplayPresentation.render(livingEntity, matrices, vertexConsumers, tickDelta))
        {
            return;
        }

        matrices.push();

        float bodyYaw = MathHelper.lerpAngleDegrees(tickDelta, livingEntity.prevBodyYaw, livingEntity.bodyYaw);
        int overlay = LivingEntityRenderer.getOverlay(livingEntity, 0F);

        Matrix4f place = new Matrix4f(matrices.peek().getPositionMatrix());

        this.setupTransforms(livingEntity, matrices, bodyYaw, tickDelta);

        RenderSystem.enableBlend();

        if (livingEntity.getForm() != null)
        {
            LiveMotion.begin(livingEntity.getForm(), livingEntity, tickDelta, matrices, place);

            try
            {
                FormUtilsClient.render(livingEntity.getForm(), new FormRenderingContext()
                    .set(FormRenderType.ENTITY, livingEntity.getEntity(), matrices, light, overlay, tickDelta)
                    .camera(MinecraftClient.getInstance().gameRenderer.getCamera()));
            }
            finally
            {
                MotionBakes.end(livingEntity.getForm());
            }
        }

        RenderSystem.disableBlend();

        matrices.pop();

        super.render(livingEntity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    protected boolean isVisible(ActorEntity entity)
    {
        return !entity.isInvisible();
    }

    @Override
    public boolean shouldRender(ActorEntity entity, Frustum frustum, double x, double y, double z)
    {
        /* Recorded forms and anchors can lie outside the delayed network bounding box. */
        return ActorReplayPresentation.find(entity, 0F) != null || super.shouldRender(entity, frustum, x, y, z);
    }

    @Override
    protected float getShadowRadius(ActorEntity entity)
    {
        return ActorReplayPresentation.find(entity, 0F) == null ? super.getShadowRadius(entity) : 0F;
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

    protected void setupTransforms(ActorEntity entity, MatrixStack matrices, float bodyYaw, float tickDelta)
    {
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-bodyYaw));

        if (entity.deathTime > 0 && !this.fallsByItself(entity.getForm()))
        {
            float deathAngle = (entity.deathTime + tickDelta - 1F) / 20F * 1.6F;

            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(Math.min(MathHelper.sqrt(deathAngle), 1F) * 90F));
        }
    }
}
