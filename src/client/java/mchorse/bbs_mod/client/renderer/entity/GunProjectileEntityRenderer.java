package mchorse.bbs_mod.client.renderer.entity;

import mchorse.bbs_mod.client.render.DeferredWorldDraws;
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

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

public class GunProjectileEntityRenderer extends EntityRenderer<GunProjectileEntity, GunProjectileEntityRenderer.GunProjectileRenderState>
{
    public GunProjectileEntityRenderer(EntityRendererProvider.Context ctx)
    {
        super(ctx);
    }

    @Override
    public GunProjectileRenderState createRenderState()
    {
        return new GunProjectileRenderState();
    }

    @Override
    public void extractRenderState(GunProjectileEntity projectile, GunProjectileRenderState state, float tickDelta)
    {
        super.extractRenderState(projectile, state, tickDelta);

        state.projectile = projectile;
        state.form = projectile.getForm();
        state.entity = projectile.getWrappingEntity();

        GunProperties properties = projectile.getProperties();
        state.properties = properties;

        if (properties != null)
        {
            int out = properties.lifeSpan - 2;

            state.bodyYaw = Mth.rotLerp(tickDelta, projectile.lastYaw, projectile.getYRot());
            state.pitch = Mth.rotLerp(tickDelta, projectile.lastPitch, projectile.getXRot());
            state.scale = Lerps.envelope(projectile.tickCount + tickDelta, 0, properties.fadeIn, out - properties.fadeOut, out);
        }

        state.tickDelta = tickDelta;
    }

    @Override
    public void submit(GunProjectileRenderState state, PoseStack matrices, SubmitNodeCollector renderCommandQueue, CameraRenderState cameraRenderState)
    {
        matrices.pushPose();

        GunProperties properties = state.properties;

        Matrix4f place = new Matrix4f(matrices.last().pose());

        if (properties != null)
        {
            if (properties.yaw)
            {
                matrices.rotate(Axis.YP.rotationDegrees(state.bodyYaw));
            }

            if (properties.pitch)
            {
                matrices.rotate(Axis.XP.rotationDegrees(-state.pitch));
            }

            matrices.scale(state.scale, state.scale, state.scale);
            MatrixStackUtils.applyTransform(matrices, properties.projectileTransform);
        }

        if (state.form != null)
        {
            int light = cameraRenderState.blockPos != null ? LightCoordsUtil.getLightCoords(Minecraft.getInstance().level, cameraRenderState.blockPos) : 0xF000F0;

            /* Forms draw immediately, which must happen inside the main pass since 26.2. */
            DeferredWorldDraws.run(matrices, (stack) -> renderForm(state, stack, light, place));
        }

        matrices.popPose();

        super.submit(state, matrices, renderCommandQueue, cameraRenderState);
    }

    private static void renderForm(GunProjectileRenderState state, PoseStack matrices, int light, Matrix4f place)
    {
        GlStateManager._enableDepthTest();

        if (state.projectile != null)
        {
            LiveMotion.begin(state.form, state.projectile, state.tickDelta, matrices, place);
        }

        try
        {
            FormUtilsClient.render(state.form, new FormRenderingContext()
                .set(FormRenderType.ENTITY, state.entity, matrices, light, OverlayTexture.NO_OVERLAY, state.tickDelta)
                .camera(Minecraft.getInstance().gameRenderer.mainCamera()));
        }
        finally
        {
            MotionBakes.end(state.form);
        }

        GlStateManager._disableDepthTest();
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
