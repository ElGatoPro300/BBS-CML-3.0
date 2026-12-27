package mchorse.bbs_mod.client.renderer.entity;

import mchorse.bbs_mod.entity.GunProjectileEntity;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.items.GunProperties;
import mchorse.bbs_mod.modifiers.motion.LiveMotion;
import mchorse.bbs_mod.modifiers.motion.MotionBakes;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlStateManager;

public class GunProjectileEntityRenderer extends EntityRenderer<GunProjectileEntity, GunProjectileEntityRenderer.GunProjectileRenderState>
{
    public GunProjectileEntityRenderer(EntityRendererFactory.Context ctx)
    {
        super(ctx);
    }

    @Override
    public GunProjectileRenderState createRenderState()
    {
        return new GunProjectileRenderState();
    }

    @Override
    public void updateRenderState(GunProjectileEntity projectile, GunProjectileRenderState state, float tickDelta)
    {
        super.updateRenderState(projectile, state, tickDelta);

        state.projectile = projectile;
        state.form = projectile.getForm();
        state.entity = projectile.getWrappingEntity();

        GunProperties properties = projectile.getProperties();
        state.properties = properties;

        if (properties != null)
        {
            int out = properties.lifeSpan - 2;

            state.bodyYaw = MathHelper.lerpAngleDegrees(tickDelta, projectile.lastYaw, projectile.getYaw());
            state.pitch = MathHelper.lerpAngleDegrees(tickDelta, projectile.lastPitch, projectile.getPitch());
            state.scale = Lerps.envelope(projectile.age + tickDelta, 0, properties.fadeIn, out - properties.fadeOut, out);
        }

        state.tickDelta = tickDelta;
    }

    @Override
    public void render(GunProjectileRenderState state, MatrixStack matrices, OrderedRenderCommandQueue renderCommandQueue, CameraRenderState cameraRenderState)
    {
        matrices.push();

        GunProperties properties = state.properties;

        Matrix4f place = new Matrix4f(matrices.peek().getPositionMatrix());

        if (properties != null)
        {
            if (properties.yaw)
            {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(state.bodyYaw));
            }

            if (properties.pitch)
            {
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-state.pitch));
            }

            matrices.scale(state.scale, state.scale, state.scale);
            MatrixStackUtils.applyTransform(matrices, properties.projectileTransform);
        }

        GlStateManager._enableDepthTest();

        if (state.form != null)
        {
            if (state.projectile != null)
            {
                LiveMotion.begin(state.form, state.projectile, state.tickDelta, matrices, place);
            }

            try
            {
                FormUtilsClient.render(state.form, new FormRenderingContext()
                    .set(FormRenderType.ENTITY, state.entity, matrices, cameraRenderState.blockPos != null ? WorldRenderer.getLightmapCoordinates(MinecraftClient.getInstance().world, cameraRenderState.blockPos) : 0xF000F0, OverlayTexture.DEFAULT_UV, state.tickDelta)
                    .camera(MinecraftClient.getInstance().gameRenderer.getCamera()));
            }
            finally
            {
                MotionBakes.end(state.form);
            }
        }

        GlStateManager._disableDepthTest();

        matrices.pop();

        super.render(state, matrices, renderCommandQueue, cameraRenderState);
    }

    public static class GunProjectileRenderState extends EntityRenderState
    {
        public GunProjectileEntity projectile;
        public Form form;
        public IEntity entity;
        public GunProperties properties;
        public float bodyYaw;
        public float pitch;
        public float scale;
        public float tickDelta;
    }
}
