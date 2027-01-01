package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.mixin.client.EntityRendererDispatcherInvoker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import org.joml.Math;

import com.mojang.blaze3d.vertex.PoseStack;

/** Draws the entities of the game. */
public final class EntityDraws
{
    private EntityDraws()
    {}

    /** Where the stack is. The yaw is the one the game gives to the renderers, in the versions that give it apart from the entity. */
    public static void draw(EntityRenderDispatcher dispatcher, Entity entity, float yaw, float tickDelta, PoseStack stack, MultiBufferSource consumers, int light)
    {
        dispatcher.render(entity, 0D, 0D, 0D, yaw, tickDelta, stack, consumers, light);
    }

    /** What its renderer alone draws: no shadow, fire nor hitbox. */
    public static void alone(Entity entity, float tickDelta, PoseStack stack, MultiBufferSource consumers, int light)
    {
        renderer(entity).render(entity, 0F, tickDelta, stack, consumers, light);
    }

    /** The round shadow of an entity, where the stack is. */
    public static void shadow(PoseStack matrices, MultiBufferSource consumers, Entity entity, float opacity, float tickDelta, float radius)
    {
        EntityRendererDispatcherInvoker.bbs$renderShadow(matrices, consumers, entity, opacity, tickDelta, entity.level(), radius);
    }

    /** @return the texture its renderer gives for it, or {@code null} */
    public static ResourceLocation texture(Entity entity)
    {
        EntityRenderer<Entity> renderer = renderer(entity);

        return renderer == null ? null : renderer.getTextureLocation(entity);
    }

    /** Poses the model of an entity as its draw would. {@code null} for the ones whose renderer has no model to pose. */
    @SuppressWarnings("unchecked")
    public static EntityModel<?> pose(LivingEntity entity, float tickDelta)
    {
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity) instanceof LivingEntityRenderer<?, ?> renderer))
        {
            return null;
        }

        EntityModel<LivingEntity> model = (EntityModel<LivingEntity>) renderer.getModel();
        float limbAngle = entity.walkAnimation.position(tickDelta) * (entity.isBaby() ? 3F : 1F);
        float limbDistance = Math.min(entity.walkAnimation.speed(tickDelta), 1F);
        float bodyYaw = Mth.rotLerp(tickDelta, entity.yBodyRotO, entity.yBodyRot);
        float headYaw = Mth.rotLerp(tickDelta, entity.yHeadRotO, entity.yHeadRot);
        float pitch = Mth.lerp(tickDelta, entity.xRotO, entity.getXRot());

        model.young = entity.isBaby();
        model.prepareMobModel(entity, limbAngle, limbDistance, tickDelta);
        model.setupAnim(entity, limbAngle, limbDistance, entity.tickCount + tickDelta, Mth.wrapDegrees(headYaw - bodyYaw), pitch);

        return model;
    }

    @SuppressWarnings("unchecked")
    private static EntityRenderer<Entity> renderer(Entity entity)
    {
        return (EntityRenderer<Entity>) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
    }
}
