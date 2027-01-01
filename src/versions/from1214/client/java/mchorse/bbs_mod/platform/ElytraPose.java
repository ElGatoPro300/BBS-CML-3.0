package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationEntity;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.object.equipment.ElytraModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ElytraAnimationState;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** The wings of the game, in the pose of a player that flies with them. */
public final class ElytraPose
{
    public static final Identifier TEXTURE = Ids.of("minecraft", "textures/entity/equipment/wings/elytra.png");

    public final ModelPart root = ElytraModel.createLayer().bakeRoot();
    private final ElytraModel model = new ElytraModel(this.root);
    private final HumanoidRenderState state = new HumanoidRenderState();
    private ElytraAnimationState flight;

    /** Folds them, as when they are put on. */
    public void reset(PlayerAnimationEntity entity)
    {
        this.flight = new ElytraAnimationState(entity);
    }

    /** @param ticked whether a tick went by since the last time */
    public void apply(PlayerAnimationEntity entity, float age, float transition, boolean ticked)
    {
        if (ticked)
        {
            this.flight.tick();
        }

        this.state.isCrouching = entity.isShiftKeyDown();
        this.state.elytraRotX = this.flight.getRotX(transition);
        this.state.elytraRotY = this.flight.getRotY(transition);
        this.state.elytraRotZ = this.flight.getRotZ(transition);
        this.model.setupAnim(this.state);
    }

    public void draw(PoseStack matrices, VertexConsumer vertices, int light)
    {
        ModelDraws.render(this.model, matrices, vertices, light, OverlayTexture.NO_OVERLAY);
    }
}
