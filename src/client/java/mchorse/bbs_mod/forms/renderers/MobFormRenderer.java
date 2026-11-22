package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.EntityPreviewRenderHelper;
import mchorse.bbs_mod.client.render.PreviewEntityIds;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationEntity;
import mchorse.bbs_mod.effects.color.render.FormColorDraw;
import mchorse.bbs_mod.entity.EntitySpawnRequests;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.ITickable;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.mob.MobAnimationRenderScope;
import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;
import mchorse.bbs_mod.forms.renderers.mob.MobSkeleton;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.FormLighting;
import mchorse.bbs_mod.mixin.LimbAnimatorAccessor;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueInput;

import org.joml.Matrix4f;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class MobFormRenderer extends FormRenderer<MobForm> implements ITickable
{

    public static final GameProfile WIDE = new GameProfile(UUID.fromString("b99a2400-28a8-4288-92dc-924beafbf756"), "McHorseYT");
    public static final GameProfile SLIM = new GameProfile(UUID.fromString("5477bd28-e672-4f87-a209-c03cf75f3606"), "osmiq");

    private Entity entity;

    private String lastId = "";
    private String lastNBT = "";
    private boolean lastSlim;

    public float prevHandSwing;
    private float prevYawHead;
    private float prevPitch;

    private EntityModel<?> skeletonModel;
    private MobSkeleton skeleton;

    public MobFormRenderer(MobForm form)
    {
        super(form);
    }

    public MobSkeleton getSkeleton()
    {
        this.ensureEntity();

        if (this.entity != null && Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(this.entity) instanceof LivingEntityRenderer renderer)
        {
            EntityModel<?> model = renderer.getModel();

            if (this.skeletonModel != model)
            {
                this.skeletonModel = model;
                this.skeleton = new MobSkeleton(model);
            }
        }
        else
        {
            this.skeletonModel = null;
            this.skeleton = null;
        }

        return this.skeleton;
    }

    public boolean supportsAnimation(String property)
    {
        this.ensureEntity();
        return MobAnimationRenderScope.supports(this.entity, property);
    }

    @Override
    public List<String> getBones()
    {
        MobSkeleton skeleton = this.getSkeleton();

        return skeleton == null ? super.getBones() : new ArrayList<>(skeleton.getParts().keySet());
    }

    @Override
    public void collectMatrices(IEntity entity, PoseStack stack, MatrixCache matrices, String prefix, float transition)
    {
        super.collectMatrices(entity, stack, matrices, prefix, transition);
        MobSkeleton skeleton = this.getSkeleton();

        if (skeleton == null || !(this.entity instanceof LivingEntity living))
        {
            return;
        }

        stack.pushPose();
        this.applyTransforms(stack, false, transition);
        MobPoseRenderContext.enter(skeleton, this.form.pose.get(), this.form.poseOverlay.get(), matrices, prefix);

        try (MobAnimationRenderScope animation = new MobAnimationRenderScope(this.entity, this.form, transition))
        {
            if (this.entity instanceof PlayerAnimationEntity player)
            {
                player.prepare(entity);
                MobPoseRenderContext.animation(entity, transition);
            }

            EntityPreviewRenderHelper.renderEntity(this.entity, stack, transition, LightTexture.FULL_BRIGHT);
        }
        finally
        {
            if (this.entity instanceof PlayerAnimationEntity player)
            {
                player.clearAnimationTarget();
            }

            MobPoseRenderContext.exit();
            stack.popPose();
        }
    }

    @Override
    protected void updateStencilMap(FormRenderingContext context)
    {
        super.updateStencilMap(context);

        if (context.stencilMap.increment)
        {
            for (String bone : this.getBones())
            {
                context.stencilMap.addPicking(this.form, bone);
            }
        }
    }

    private void bindTexture()
    {
        Link link = this.form.texture.get();

        if (link != null)
        {
            BBSModClient.getTextures().bindTexture(link);
        }
    }

    private void ensureEntity()
    {
        String id = this.form.mobID.get();
        String nbt = this.form.mobNBT.get();
        boolean slim = this.form.slim.get();

        if (!this.lastId.equals(id) || !this.lastNBT.equals(nbt) || slim != this.lastSlim)
        {
            this.lastId = id;
            this.lastNBT = nbt;
            this.lastSlim = slim;
            this.entity = null;
        }

        if (this.entity != null && this.entity.level() == Minecraft.getInstance().level)
        {
            return;
        }

        CompoundTag compound = new CompoundTag();

        try
        {
            compound = TagParser.parseCompoundFully(nbt);
        }
        catch (Exception e)
        {}

        this.entity = PreviewEntityIds.assign(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(id)).create(Minecraft.getInstance().level, EntitySpawnRequests.LOAD));

        if (this.entity == null && this.form.isPlayer())
        {
            this.entity = new PlayerAnimationEntity(Minecraft.getInstance().level, slim ? SLIM : WIDE);
        }

        if (this.entity != null)
        {
            compound.putString("id", id);
            ValueInput readView = TagValueInput.create(ProblemReporter.DISCARDING, this.entity.registryAccess(), compound);
            this.entity.load(readView);
            this.entity.noPhysics = true;
        }
    }

    @Override
    protected void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        context.batcher.flush();

        this.ensureEntity();

        if (this.entity != null)
        {
            PoseStack stack = new PoseStack();

            stack.pushPose();

            Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);
            CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
            float scale = this.form.uiScale.get();
            float width = this.entity.getBbWidth();
            float height = this.entity.getBbHeight();

            scale = scale * Math.min(1.8F / Math.max(width, height), 1F);

            this.applyTransforms(uiMatrix, context.getTransition());
            MatrixStackUtils.multiply(stack, uiMatrix);
            stack.scale(scale, scale, scale);

            if (!this.form.mobID.get().equals("minecraft:ender_dragon"))
            {
                stack.rotate(Axis.YP.rotation(MathUtils.PI));
            }

            stack.last().normal().getScale(Vectors.EMPTY_3F);
            stack.last().normal().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

            BooleanHolder first = new BooleanHolder();

            CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
            {
                if (!first.bool)
                {
                    this.bindTexture();

                    first.bool = true;
                }
            });

            FormLighting.get().entity();

            GlStateManager._enableDepthTest();
            GlStateManager._depthMask(true);
            GlStateManager._depthFunc(DepthConvention.CLOSER_OR_EQUAL);

            try
            {
                consumers.setUI(true);
                MobPoseRenderContext.enter(this.getSkeleton(), this.form.pose.get(), this.form.poseOverlay.get());
                try (MobAnimationRenderScope animation = new MobAnimationRenderScope(this.entity, this.form, context.getTransition()))
                {
                    new FormColorDraw(this.form.colorEffects.get(), stack, false).run(() ->
                    {
                        EntityPreviewRenderHelper.renderEntity(this.entity, stack, context.getTransition(), LightTexture.FULL_BRIGHT);
                        consumers.endBatch();
                    });
                }
                finally
                {
                    MobPoseRenderContext.exit();
                    consumers.setUI(false);
                }
            }
            finally
            {
                CustomVertexConsumerProvider.clearRunnables();
            }

            BBSRendering.restoreGuiRenderState();
            BBSRendering.clearTextureUnit0();

            stack.popPose();

            /* Entity UI fills depth; clear so later 2D UI in the same cell is not buried. */
            DepthConvention.clearDepth();
            GlStateManager._depthFunc(GL11.GL_ALWAYS);
        }
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        this.ensureEntity();

        if (this.entity != null)
        {
            CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
            int light = context.light;
            BooleanHolder first = new BooleanHolder();

            if (context.isPicking())
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    if (!first.bool)
                    {
                        this.bindTexture();
                        first.bool = true;
                    }

                    this.setupTarget(context, BBSShaders.getPickerModelsProgram());
                });

                light = 0;
            }
            else
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    if (!first.bool)
                    {
                        this.bindTexture();

                        first.bool = true;
                    }
                });
            }

            GlStateManager._enableDepthTest();
            GlStateManager._depthMask(true);
            GlStateManager._depthFunc(DepthConvention.CLOSER_OR_EQUAL);

            if (!context.isPicking())
            {
                BBSRendering.prepareVanillaEntityLighting();
            }

            try
            {
                context.stack.pushPose();

                if (this.form.mobID.get().equals("minecraft:ender_dragon"))
                {
                    context.stack.rotate(Axis.YP.rotation(MathUtils.PI));
                }

                if (this.entity instanceof LivingEntity entity)
                {
                    int u = context.overlay & '\uffff';
                    int v = context.overlay >> 16 & '\uffff';

                    entity.hurtTime = v != 10 ? 100 : 0;
                }

                if (context.isPicking())
                {
                    MobPoseRenderContext.enterPicking(this.getSkeleton(), this.form.pose.get(), this.form.poseOverlay.get(), context.stencilMap);
                }
                else
                {
                    MobPoseRenderContext.enter(this.getSkeleton(), this.form.pose.get(), this.form.poseOverlay.get());
                }

                if (this.entity instanceof PlayerAnimationEntity player)
                {
                    player.prepare(context.entity);
                    MobPoseRenderContext.animation(context.entity, context.getTransition());
                }

                try (MobAnimationRenderScope animation = new MobAnimationRenderScope(this.entity, this.form, context.getTransition()))
                {
                    EntityPreviewRenderHelper.renderEntity(this.entity, context.stack, context.getTransition(), context.light);
                }
                finally
                {
                    if (this.entity instanceof PlayerAnimationEntity player)
                    {
                        player.clearAnimationTarget();
                    }

                    MobPoseRenderContext.exit();
                }

                consumers.endBatch();

                context.stack.popPose();
            }
            finally
            {
                CustomVertexConsumerProvider.clearRunnables();
                BBSRendering.clearTextureUnit0();
            }

            GlStateManager._enableDepthTest();
        }
    }

    @Override
    public void tick(IEntity entity)
    {
        this.ensureEntity();

        if (this.entity != null)
        {
            this.entity.tick();

            this.entity.xRotO = this.prevPitch;
            this.entity.yRotO = 0F;

            if (this.entity instanceof LivingEntity livingEntity)
            {
                livingEntity.yHeadRotO = this.prevYawHead;
                livingEntity.yBodyRotO = 0F;

                /* Limb swing is so ugly */
                if (livingEntity.walkAnimation instanceof LimbAnimatorAccessor a && entity.getLimbAnimator() instanceof LimbAnimatorAccessor b)
                {
                    a.setPrevSpeed(b.getPrevSpeed());
                    a.setSpeed(b.getSpeed());
                    a.setPos(b.getPos());
                }

                /* Arm swing */
                float handSwingProgress = entity.getHandSwingProgress(0F);

                if (handSwingProgress < this.prevHandSwing)
                {
                    this.prevHandSwing = 0;
                }

                if (handSwingProgress > 0 && this.prevHandSwing == 0)
                {
                    livingEntity.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
                }

                this.prevHandSwing = handSwingProgress;
            }

            this.entity.setYRot(0F);
            this.entity.setYHeadRot(entity.getHeadYaw() - entity.getBodyYaw());
            this.entity.setXRot(entity.getPitch());
            this.entity.setYBodyRot(0F);

            this.entity.setPosRaw(entity.getX(), entity.getY(), entity.getZ());
            this.entity.setOnGround(entity.isOnGround());
            this.entity.setShiftKeyDown(entity.isSneaking());
            this.entity.setSprinting(entity.isSprinting());
            this.entity.setPose(entity.getEntityPose());
            if (this.entity instanceof LivingEntity living)
            {
                living.setItemSlot(EquipmentSlot.MAINHAND, entity.getEquipmentStack(EquipmentSlot.MAINHAND));
                living.setItemSlot(EquipmentSlot.OFFHAND, entity.getEquipmentStack(EquipmentSlot.OFFHAND));
                living.setItemSlot(EquipmentSlot.HEAD, entity.getEquipmentStack(EquipmentSlot.HEAD));
                living.setItemSlot(EquipmentSlot.CHEST, entity.getEquipmentStack(EquipmentSlot.CHEST));
                living.setItemSlot(EquipmentSlot.LEGS, entity.getEquipmentStack(EquipmentSlot.LEGS));
                living.setItemSlot(EquipmentSlot.FEET, entity.getEquipmentStack(EquipmentSlot.FEET));
            }
            this.entity.tickCount = entity.getAge();
            this.entity.noPhysics = true;

            this.prevYawHead = entity.getHeadYaw() - entity.getBodyYaw();
            this.prevPitch = entity.getPitch();
        }
    }

    private static class BooleanHolder
    {
        public boolean bool;
    }
}
