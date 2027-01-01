package mchorse.bbs_mod.client.renderer;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.blocks.entities.ModelProperties;
import mchorse.bbs_mod.client.BBSRendering;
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
import mchorse.bbs_mod.mixin.client.EntityRendererDispatcherInvoker;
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
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

public class ModelBlockEntityRenderer implements BlockEntityRenderer<ModelBlockEntity>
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

        if (entity == null || entity.getWorld() != world)
        {
            entity = new ActorEntity(BBSMod.ACTOR_ENTITY, world);
        }

        entity.setPos(x, y, z);
        entity.lastRenderX = x;
        entity.lastRenderY = y;
        entity.lastRenderZ = z;
        entity.prevX = x;
        entity.prevY = y;
        entity.prevZ = z;

        double distance = MinecraftClient.getInstance().getEntityRenderDispatcher().getSquaredDistanceToCamera(x, y, z);

        opacity = (float) ((1D - distance / 256D) * opacity);

        float baseRadius = 0.5F;

        matrices.push();
        matrices.translate(tx, ty, tz);
        matrices.scale(Math.max(0.001F, radiusX / baseRadius), 1F, Math.max(0.001F, radiusZ / baseRadius));

        EntityRenderState state = new EntityRenderState();
        state.x = x;
        state.y = y;
        state.z = z;

        EntityRendererDispatcherInvoker.bbs$renderShadow(matrices, provider, state, opacity, tickDelta, entity.getWorld(), baseRadius);

        matrices.pop();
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

    /**
     * The blocks that the game drew into the shadow map in the shadow pass that is running, and in the one before. Where the game does not draw block entities
     * into the shadow map (Iris with Sodium on NeoForge), the second set stays empty and {@link #renderIntoShadowMap} draws them.
     */
    private static Set<ModelBlockEntity> shadowDrawnNow = Collections.newSetFromMap(new IdentityHashMap<>());
    private static Set<ModelBlockEntity> shadowDrawnBefore = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final ModelBlockEntityRenderer SHADOW_HELPER = new ModelBlockEntityRenderer(null);

    public ModelBlockEntityRenderer(BlockEntityRendererFactory.Context ctx)
    {}

    @Override
    public boolean rendersOutsideBoundingBox(ModelBlockEntity blockEntity)
    {
        return blockEntity.getProperties().isGlobal();
    }

    @Override
    public void render(ModelBlockEntity entity, float tickDelta, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, int overlay)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        ModelProperties properties = entity.getProperties();
        Transform transform = properties.getTransform();
        BlockPos pos = entity.getPos();

        if (BBSRendering.isIrisShadowPass())
        {
            /* The game drew this block into the shadow map: the explicit draw (renderIntoShadowMap) is not needed for it */
            shadowDrawnNow.add(entity);
        }

        Matrix4f parent = new Matrix4f(matrices.peek().getPositionMatrix()).invert();
        Matrix4f stackToWorld = new Matrix4f().translation(pos.getX(), pos.getY(), pos.getZ()).mul(parent);

        try (FluidLiveManager.BlockScope ignored = BBSModClient.getLiveFluids().openBlock(entity.getEntity(), stackToWorld))
        {
            this.renderModelBlockBody(mc, entity, properties, transform, pos, tickDelta, matrices, vertexConsumers, overlay);
        }
    }

    private void renderModelBlockBody(
        MinecraftClient mc,
        ModelBlockEntity entity,
        ModelProperties properties,
        Transform transform,
        BlockPos pos,
        float tickDelta,
        MatrixStack matrices,
        VertexConsumerProvider vertexConsumers,
        int overlay
    )
    {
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

            RenderSystem.enableDepthTest();
            BBSRendering.setupMatchingWorldDiffuseLighting();
            FormRenderingContext formContext = new FormRenderingContext()
                .set(FormRenderType.MODEL_BLOCK, entity.getEntity(), matrices, lightAbove, overlay, tickDelta)
                .camera(camera);
            MatrixStackUtils.applyTransform(formContext.world, applied);
            renderForm(properties.getForm(), pos, applied, formContext);
            RenderSystem.disableDepthTest();

            if (this.canRenderAxes(entity) && UIBaseMenu.renderAxes && !BBSSettings.gizmos.get())
            {
                matrices.push();
                MatrixStackUtils.scaleBack(matrices);
                Draw.coolerAxes(matrices, 0.5F, 0.01F, 0.51F, 0.02F);
                matrices.pop();
            }

            matrices.pop();
        }

        RenderSystem.disableDepthTest();

        if (mc.getDebugHud().shouldShowDebugHud())
        {
            Draw.renderBox(matrices, -0.5D, 0, -0.5D, 1, 1, 1, 0, 0.5F, 1F, 0.5F);
        }

        matrices.pop();

        ModelBlockLockRenderer.renderLocked(entity, matrices);

        if (properties.isShadow())
        {
            float tx = 0.5F + transform.translate.x;
            float ty = transform.translate.y;
            float tz = 0.5F + transform.translate.z;
            double x = pos.getX() + tx;
            double y = pos.getY() + ty;
            double z = pos.getZ() + tz;

            renderShadow(vertexConsumers, matrices, tickDelta, x, y, z, tx, ty, tz);
        }
    }

    /** Called once at the start of the draw of the model blocks into a shadow pass: the blocks the game drew in the pass before are the ones it draws itself. */
    public static void beginShadowPass()
    {
        Set<ModelBlockEntity> drawn = shadowDrawnBefore;

        shadowDrawnBefore = shadowDrawnNow;
        shadowDrawnNow = drawn;
        shadowDrawnNow.clear();
    }

    /**
     * Draws a model block into the shadow map by hand, for the loaders where the game does not draw block entities into it. It skips the blocks that the game
     * drew in the previous shadow pass, so where it does draw them they are not drawn twice. Only the forms with the shader shadow on cast a shadow.
     *
     * @param shadowStack the stack of the shadow pass, relative to the camera
     */
    public static void renderIntoShadowMap(ModelBlockEntity entity, MatrixStack shadowStack, float tickDelta, double camX, double camY, double camZ)
    {
        if (entity == null || entity.isRemoved() || entity.getWorld() == null || shadowDrawnBefore.contains(entity) || BBSRendering.shouldHideChromaBlockEntity(entity))
        {
            return;
        }

        ModelProperties properties = entity.getProperties();
        Form form = properties.getForm();

        if (form == null || !form.shaderShadow.get() || !SHADOW_HELPER.canRender(entity))
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        Transform transform = properties.getTransform();
        BlockPos pos = entity.getPos();
        Transform applied = transform;

        shadowStack.push();
        shadowStack.translate(pos.getX() - camX, pos.getY() - camY, pos.getZ() - camZ);
        shadowStack.translate(0.5F, 0F, 0.5F);

        if (properties.isLookAt())
        {
            applied = applyLookingAnimation(mc, entity, properties, tickDelta);
        }

        MatrixStackUtils.applyTransform(shadowStack, applied);

        try
        {
            RenderSystem.enableDepthTest();
            renderForm(form, pos, applied, new FormRenderingContext()
                .set(FormRenderType.MODEL_BLOCK, entity.getEntity(), shadowStack, BBSRendering.resolveModelBlockLight(entity), OverlayTexture.DEFAULT_UV, tickDelta)
                .camera(mc.gameRenderer.getCamera()));
        }
        finally
        {
            shadowStack.pop();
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
            : camera.getPos();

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
