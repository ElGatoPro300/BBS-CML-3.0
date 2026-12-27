package mchorse.bbs_mod.client.renderer;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.blocks.entities.ModelProperties;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.client.renderer.entity.ActorEntityRenderer;
import mchorse.bbs_mod.collab.locks.ModelBlockLockRenderer;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.fluid.FluidLiveManager;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.WorldRenderScope;
import mchorse.bbs_mod.modifiers.LiveModifierClock;
import mchorse.bbs_mod.modifiers.motion.LiveMotion;
import mchorse.bbs_mod.modifiers.motion.MotionBakes;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockPanel;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import com.mojang.blaze3d.opengl.GlStateManager;

public class ModelBlockEntityRenderer implements BlockEntityRenderer<ModelBlockEntity, ModelBlockEntityRenderState>
{
    private static ActorEntity entity;

    /** Draws the form of a block, which only moves by its transform, its look and what it does by itself. */
    private static void renderForm(Form form, BlockPos pos, Transform placed, FormRenderingContext context)
    {
        LiveMotion.begin(form, LiveModifierClock.now(), new Vector3d(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D), placed.createMatrix());

        try
        {
            FormUtilsClient.render(form, context);
        }
        finally
        {
            MotionBakes.end(form);
        }
    }

    public static void renderShadow(VertexConsumerProvider provider, MatrixStack matrices, float tickDelta, double x, double y, double z, float tx, float ty, float tz)
    {
        renderShadow(provider, matrices, tickDelta, x, y, z, tx, ty, tz, 0.5F, 1F);
    }

    public static void renderShadow(VertexConsumerProvider provider, MatrixStack matrices, float tickDelta, double x, double y, double z, float tx, float ty, float tz, float radius, float opacity)
    {
        renderShadow(provider, matrices, tickDelta, x, y, z, tx, ty, tz, radius, radius, opacity);
    }

    /**
     * The vanilla ground blob only has one radius, so a size that differs along X and Z scales the matrix. {@code x / y / z} is the
     * point sampled for the ground and the fade by height, so it stays at the feet; {@code tx / ty / tz} moves the drawn blob.
     */
    public static void renderShadow(VertexConsumerProvider provider, MatrixStack matrices, float tickDelta, double x, double y, double z, float tx, float ty, float tz, float radiusX, float radiusZ, float opacity)
    {
        ClientWorld world = MinecraftClient.getInstance().world;

        if (world == null)
        {
            return;
        }

        if (entity == null || entity.getEntityWorld() != world)
        {
            entity = new ActorEntity(BBSMod.ACTOR_ENTITY, world);
        }

        entity.setPos(x, y, z);
        entity.lastRenderX = x;
        entity.lastRenderY = y;
        entity.lastRenderZ = z;

        if (BBSRendering.isIrisShadowPass() || (BBSRendering.isIrisShadersEnabled() && !BBSRendering.isRenderingIsolatedContent()) || (radiusX <= 0F && radiusZ <= 0F) || opacity <= 0F)
        {
            return;
        }

        float baseRadius = 0.5F;
        ActorEntityRenderer renderer = (ActorEntityRenderer) MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(entity);
        ActorEntityRenderer.ActorEntityRenderState state = renderer.createShadowState(entity, baseRadius, opacity, tickDelta);
        matrices.push();
        try
        {
            matrices.translate(tx, ty, tz);
            matrices.scale(Math.max(0.001F, radiusX / baseRadius), 1F, Math.max(0.001F, radiusZ / baseRadius));
            FormRenderCommands.get().render(queue -> queue.submitShadowPieces(matrices, state.shadowRadius, state.shadowPieces));
        }
        finally
        {
            matrices.pop();
        }
    }

    private FluidLiveManager.BlockScope openLiveBlock(ModelBlockEntityRenderState state, MatrixStack matrices)
    {
        if (state.entity == null)
        {
            return null;
        }
        BlockPos position = state.entity.getPos();
        Matrix4f parent = new Matrix4f(matrices.peek().getPositionMatrix()).invert();
        Matrix4f toWorld = new Matrix4f().translation(position.getX(), position.getY(), position.getZ()).mul(parent);

        return BBSModClient.getLiveFluids().openBlock(state.entity.getEntity(), toWorld);
    }

    private static float getHeadYaw(float constraint, float yawDelta, float travel)
    {
        float headLimit = (float) Math.toRadians(constraint);
        float headYawBase = MathUtils.clamp(yawDelta, -headLimit, headLimit);

        float syncStart = (float) Math.toRadians(315D);
        float syncRange = (float) Math.toRadians(45D);
        float t = 0F;

        if (travel >= syncStart)
        {
            t = Math.min(1F, (travel - syncStart) / syncRange);
        }

        return headYawBase * (1F - t);
    }

    public ModelBlockEntityRenderer(BlockEntityRendererFactory.Context ctx)
    {}

    @Override
    public ModelBlockEntityRenderState createRenderState()
    {
        return new ModelBlockEntityRenderState();
    }

    @Override
    public void updateRenderState(ModelBlockEntity blockEntity, ModelBlockEntityRenderState state, float tickProgress, Vec3d cameraPos, ModelCommandRenderer.CrumblingOverlayCommand crumblingOverlay)
    {
        BlockEntityRenderer.super.updateRenderState(blockEntity, state, tickProgress, cameraPos, crumblingOverlay);
        state.entity = blockEntity;
        state.tickDelta = tickProgress;
        ModelProperties properties = blockEntity.getProperties();
        state.form = properties.getForm();
        state.transform = properties.getTransform();
        state.lookAt = properties.isLookAt();
        state.shadow = properties.isShadow();
    }

    @Override
    public boolean rendersOutsideBoundingBox()
    {
        return true;
    }

    @Override
    public void render(ModelBlockEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue renderCommandQueue, CameraRenderState cameraRenderState)
    {
        try (WorldRenderScope scope = new WorldRenderScope(); FluidLiveManager.BlockScope fluids = this.openLiveBlock(state, matrices))
        {
            if (state.entity == null)
            {
                return;
            }

            ModelBlockEntity entity = state.entity;
            float tickDelta = state.tickDelta;
            MinecraftClient mc = MinecraftClient.getInstance();
            ModelProperties properties = entity.getProperties();
            Transform transform = properties.getTransform();
            BlockPos pos = entity.getPos();

            matrices.push();
            matrices.translate(0.5F, 0F, 0.5F);

            if (properties.getForm() != null && this.canRender(entity))
            {
                matrices.push();

                Transform applied = transform;

                if (properties.isLookAt())
                {
                    applied = applyLookingAnimation(mc, entity, properties, tickDelta);
                }
                else
                {
                    IEntity iEntity = entity.getEntity();

                    entity.resetLookYaw();
                    iEntity.setHeadYaw(0F);
                    iEntity.setPrevHeadYaw(0F);
                    iEntity.setPitch(0F);
                    iEntity.setPrevPitch(0F);
                }

                MatrixStackUtils.applyTransform(matrices, applied);

                int lightAbove = BBSRendering.resolveModelBlockLight(entity);
                Camera camera = mc.gameRenderer.getCamera();

                GlStateManager._enableDepthTest();
                BBSRendering.setupMatchingWorldDiffuseLighting();
                FormRenderingContext formContext = new FormRenderingContext()
                    .set(FormRenderType.MODEL_BLOCK, entity.getEntity(), matrices, lightAbove, OverlayTexture.DEFAULT_UV, tickDelta)
                    .camera(camera);
                MatrixStackUtils.applyTransform(formContext.world, applied);
                renderForm(properties.getForm(), pos, applied, formContext);
                GlStateManager._disableDepthTest();

                if (this.canRenderAxes(entity) && UIBaseMenu.renderAxes && !BBSSettings.gizmos.get())
                {
                    matrices.push();
                    MatrixStackUtils.scaleBack(matrices);
                    Draw.coolerAxes(matrices, 0.5F, 0.01F, 0.51F, 0.02F);
                    matrices.pop();
                }

                matrices.pop();
            }

            GlStateManager._disableDepthTest();

            if (mc.getDebugHud().shouldShowDebugHud())
            {
                Draw.renderBox(matrices, -0.5D, 0, -0.5D, 1, 1, 1, 0, 0.5F, 1F, 0.5F);
            }

            matrices.pop();

            if (properties.isShadow())
            {
                float tx = 0.5F + transform.translate.x;
                float ty = transform.translate.y;
                float tz = 0.5F + transform.translate.z;
                double x = pos.getX() + tx;
                double y = pos.getY() + ty;
                double z = pos.getZ() + tz;

                renderShadow(FormUtilsClient.getProvider(), matrices, tickDelta, x, y, z, tx, ty, tz);
            }

            ModelBlockLockRenderer.renderLocked(entity, matrices);
        }
    }

    /** What the block is drawn with at this frame. One that looks at the camera also turns the head of its entity. */
    public static Transform getDrawnTransform(ModelBlockEntity entity, float tickDelta)
    {
        ModelProperties properties = entity.getProperties();

        if (!properties.isLookAt() || properties.getForm() == null)
        {
            return properties.getTransform();
        }

        return applyLookingAnimation(MinecraftClient.getInstance(), entity, properties, tickDelta);
    }

    private static Transform applyLookingAnimation(MinecraftClient mc, ModelBlockEntity entity, ModelProperties properties, float tickDelta)
    {
        Transform transform = properties.getTransform();
        Camera camera = mc.gameRenderer.getCamera();
        Vec3d position = !mc.options.getPerspective().isFirstPerson() && mc.player != null
            ? mc.player.getCameraPosVec(tickDelta)
            : camera.getCameraPos();

        BlockPos pos = entity.getPos();
        double x = pos.getX() + 0.5D + transform.translate.x;
        double y = pos.getY() + transform.translate.y;
        double z = pos.getZ() + 0.5D + transform.translate.z;

        double dx = position.x - x;
        double dz = position.z - z;
        double distance = Math.sqrt(dx * dx + dz * dz);

        float initialYaw = transform.rotate.y;
        float yaw = (float) Math.atan2(dx, dz);
        float yawContinuous = entity.updateLookYawContinuous(yaw);
        float yawDelta = yawContinuous - initialYaw;
        float travel = Math.abs(yawDelta) % (MathUtils.PI * 2F);

        Transform finalTransform = transform.copy();
        Form form = properties.getForm();
        boolean lookAt = form instanceof MobForm;
        float headHeight = form.hitboxHeight.get() * form.hitboxEyeHeight.get() * finalTransform.scale.y;
        float constraint = 45F;
        boolean isPitching = true;

        if (form instanceof ModelForm modelForm)
        {
            ModelInstance model = ModelFormRenderer.getModel(modelForm);

            if (model != null && model.view != null)
            {
                String headKey = model.view.headBone;

                lookAt = true;
                constraint = model.view.constraint;
                isPitching = model.view.pitch;

                if (FormUtilsClient.getBones(modelForm).contains(headKey))
                {
                    MatrixCache matrices = new MatrixCache();

                    model.captureMatrices(matrices);

                    Matrix4f matrix = matrices.get(headKey).matrix();

                    if (matrix != null)
                    {
                        headHeight = matrix.getTranslation(new Vector3f()).y * finalTransform.scale.y;
                    }
                }
            }
        }

        finalTransform.rotate.y = yawContinuous;

        if (lookAt)
        {
            IEntity iEntity = entity.getEntity();
            double deltaHead = position.y - (y + headHeight);
            float pitch = MathUtils.clamp((float) Math.atan2(deltaHead, distance), -MathUtils.PI / 2F, MathUtils.PI / 2F);
            float headYaw = getHeadYaw(constraint, yawDelta, travel);
            float anchorYaw = yawDelta - headYaw;

            if (travel >= (float) Math.toRadians(359D))
            {
                headYaw = 0F;
                anchorYaw = 0F;

                entity.snapLookYawToBase(yaw, initialYaw);
            }

            finalTransform.rotate.y = initialYaw + anchorYaw;
            headYaw = -MathUtils.toDeg(headYaw);
            pitch = -MathUtils.toDeg(isPitching ? pitch : 0F);

            iEntity.setHeadYaw(headYaw);
            iEntity.setPrevHeadYaw(headYaw);
            iEntity.setPitch(pitch);
            iEntity.setPrevPitch(pitch);
        }

        return finalTransform;
    }

    @Override
    public int getRenderDistance()
    {
        return 512;
    }

    private boolean canRenderAxes(ModelBlockEntity entity)
    {
        if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard)
        {
            return dashboard.getPanels().panel instanceof UIModelBlockPanel modelBlockPanel;
        }

        return false;
    }

    private boolean canRender(ModelBlockEntity entity)
    {
        if (!entity.getProperties().isEnabled())
        {
            return false;
        }

        if (!BBSSettings.renderAllModelBlocks.get())
        {
            return false;
        }

        if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard)
        {
            if (dashboard.getPanels().panel instanceof UIModelBlockPanel modelBlockPanel)
            {
                return !modelBlockPanel.isEditing(entity) || UIModelBlockPanel.toggleRendering;
            }
        }

        return true;
    }
}
