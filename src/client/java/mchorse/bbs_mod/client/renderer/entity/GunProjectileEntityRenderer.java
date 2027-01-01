package mchorse.bbs_mod.client.renderer.entity;

import mchorse.bbs_mod.entity.GunProjectileEntity;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.items.GunProperties;
import mchorse.bbs_mod.modifiers.motion.LiveMotion;
import mchorse.bbs_mod.modifiers.motion.MotionBakes;
import mchorse.bbs_mod.platform.Ids;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

public class GunProjectileEntityRenderer extends EntityRenderer<GunProjectileEntity>
{
    public GunProjectileEntityRenderer(EntityRendererProvider.Context ctx)
    {
        super(ctx);
    }

    @Override
    public ResourceLocation getTextureLocation(GunProjectileEntity entity)
    {
        return Ids.parse("minecraft:textures/entity/player/wide/steve.png");
    }

    @Override
    public void render(GunProjectileEntity projectile, float yaw, float tickDelta, PoseStack matrices, MultiBufferSource vertexConsumers, int light)
    {
        matrices.pushPose();

        GunProperties properties = projectile.getProperties();
        int out = properties.lifeSpan - 2;

        float bodyYaw = Mth.rotLerp(tickDelta, projectile.yRotO, projectile.getYRot());
        float pitch = Mth.rotLerp(tickDelta, projectile.xRotO, projectile.getXRot());
        Matrix4f place = new Matrix4f(matrices.last().pose());
        float scale = Lerps.envelope(projectile.tickCount + tickDelta, 0, properties.fadeIn, out - properties.fadeOut, out);

        if (properties.yaw) matrices.mulPose(Axis.YP.rotationDegrees(bodyYaw));
        if (properties.pitch) matrices.mulPose(Axis.XP.rotationDegrees(-pitch));
        matrices.scale(scale, scale, scale);
        MatrixStackUtils.applyTransform(matrices, properties.projectileTransform);

        RenderSystem.enableDepthTest();

        if (projectile.getForm() != null)
        {
            LiveMotion.begin(projectile.getForm(), projectile, tickDelta, matrices, place);

            try
            {
                FormUtilsClient.render(projectile.getForm(), new FormRenderingContext()
                    .set(FormRenderType.ENTITY, projectile.getEntity(), matrices, light, OverlayTexture.NO_OVERLAY, tickDelta)
                    .camera(Minecraft.getInstance().gameRenderer.getMainCamera()));
            }
            finally
            {
                MotionBakes.end(projectile.getForm());
            }
        }

        RenderSystem.disableDepthTest();

        matrices.popPose();

        super.render(projectile, yaw, tickDelta, matrices, vertexConsumers, light);
    }
}
