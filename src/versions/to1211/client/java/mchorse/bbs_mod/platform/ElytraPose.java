package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationEntity;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.object.equipment.ElytraModel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** The wings of the game, in the pose of a player that flies with them. */
public final class ElytraPose
{
    public static final Identifier TEXTURE = Ids.of("minecraft", "textures/entity/elytra.png");

    public final ModelPart root = ElytraModel.createLayer().bakeRoot();
    private final ElytraModel<PlayerAnimationEntity> model = new ElytraModel<>(this.root);

    /** Folds them, as when they are put on. */
    public void reset(PlayerAnimationEntity entity)
    {
        entity.elytraRotX = 0.2617994F;
        entity.elytraRotY = 0F;
        entity.elytraRotZ = -0.2617994F;
    }

    /** @param ticked whether a tick went by since the last time */
    public void apply(PlayerAnimationEntity entity, float age, float transition, boolean ticked)
    {
        /* EntityModel defaults to child rendering, which scales and lowers the wings. */
        this.model.young = false;
        this.model.setupAnim(entity, 0F, 0F, age, 0F, 0F);
    }

    public void draw(PoseStack matrices, VertexConsumer vertices, int light)
    {
        ModelDraws.render(this.model, matrices, vertices, light, OverlayTexture.NO_OVERLAY);
    }
}
