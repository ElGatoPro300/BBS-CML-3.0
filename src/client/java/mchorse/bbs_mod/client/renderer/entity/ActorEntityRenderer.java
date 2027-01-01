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
import mchorse.bbs_mod.platform.Ids;
import mchorse.bbs_mod.platform.PlatformEntityRenderer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import org.lwjgl.opengl.GL11;

public class ActorEntityRenderer extends PlatformEntityRenderer<ActorEntity>
{
    private static final float SHADOW = 0.5F;

    public static ArmorRenderer armorRenderer;

    public ActorEntityRenderer(EntityRendererProvider.Context ctx)
    {
        super(ctx);

        /* Private copies: the renderer moves and scales the parts, which must never reach the armor of vanilla players. */
        armorRenderer = new ArmorRenderer(
            new HumanoidArmorModel(LayerDefinition.create(HumanoidArmorModel.createBodyLayer(new CubeDeformation(0.5F)), 64, 32).bakeRoot()),
            new HumanoidArmorModel(LayerDefinition.create(HumanoidArmorModel.createBodyLayer(new CubeDeformation(1F)), 64, 32).bakeRoot()),
            ctx.getModelManager()
        );

        this.shadowRadius = SHADOW;
    }

    @Override
    public ResourceLocation getTextureLocation(ActorEntity entity)
    {
        return Ids.parse("minecraft:textures/entity/player/wide/steve.png");
    }

    @Override
    public void render(ActorEntity livingEntity, float yaw, float tickDelta, PoseStack matrices, MultiBufferSource vertexConsumers, int light)
    {
        this.updateShadow(livingEntity);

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

    private void renderActor(ActorEntity livingEntity, float yaw, float tickDelta, PoseStack matrices, MultiBufferSource vertexConsumers, int light)
    {
        if (ActorReplayPresentation.render(livingEntity, matrices, vertexConsumers, tickDelta))
        {
            return;
        }

        matrices.pushPose();

        float bodyYaw = Mth.rotLerp(tickDelta, livingEntity.yBodyRotO, livingEntity.yBodyRot);
        int overlay = LivingEntityRenderer.getOverlayCoords(livingEntity, 0F);

        Matrix4f place = new Matrix4f(matrices.last().pose());

        this.setupTransforms(livingEntity, matrices, bodyYaw, tickDelta);

        RenderSystem.enableBlend();

        if (livingEntity.getForm() != null)
        {
            LiveMotion.begin(livingEntity.getForm(), livingEntity, tickDelta, matrices, place);

            try
            {
                FormUtilsClient.render(livingEntity.getForm(), new FormRenderingContext()
                    .set(FormRenderType.ENTITY, livingEntity.getEntity(), matrices, light, overlay, tickDelta)
                    .camera(Minecraft.getInstance().gameRenderer.getMainCamera()));
            }
            finally
            {
                MotionBakes.end(livingEntity.getForm());
            }
        }

        RenderSystem.disableBlend();

        matrices.popPose();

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
    protected float shadowOf(ActorEntity entity)
    {
        return ActorReplayPresentation.find(entity, 0F) == null ? SHADOW : 0F;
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

    protected void setupTransforms(ActorEntity entity, PoseStack matrices, float bodyYaw, float tickDelta)
    {
        matrices.mulPose(Axis.YP.rotationDegrees(-bodyYaw));

        if (entity.deathTime > 0 && !this.fallsByItself(entity.getForm()))
        {
            float deathAngle = (entity.deathTime + tickDelta - 1F) / 20F * 1.6F;

            matrices.mulPose(Axis.ZP.rotationDegrees(Math.min(Mth.sqrt(deathAngle), 1F) * 90F));
        }
    }
}
