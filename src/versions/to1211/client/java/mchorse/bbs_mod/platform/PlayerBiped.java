package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationEntity;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.forms.entities.IEntity;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.util.Mth;

/** The body the game poses a player with. */
public final class PlayerBiped
{
    public final ModelPart head;
    public final ModelPart body;
    public final ModelPart rightArm;
    public final ModelPart leftArm;
    public final ModelPart rightLeg;
    public final ModelPart leftLeg;

    private final HumanoidModel<PlayerAnimationEntity> model = new HumanoidModel<>(HumanoidModel.createMesh(CubeDeformation.NONE, 0F).getRoot().bake(64, 64));

    public PlayerBiped()
    {
        this.head = this.model.head;
        this.body = this.model.body;
        this.rightArm = this.model.rightArm;
        this.leftArm = this.model.leftArm;
        this.rightLeg = this.model.rightLeg;
        this.leftLeg = this.model.leftLeg;
    }

    /** @param entity the one of the game that stands for the target */
    public void pose(PlayerAnimationEntity entity, IEntity target, float transition, boolean crouching)
    {
        PlayerAnimationState state = target.getPlayerAnimationState();
        this.model.crouching = crouching;
        this.model.riding = state.has(PlayerAnimationState.RIDING);
        this.model.attackTime = target.getHandSwingProgress(transition);
        this.model.swimAmount = target.getLeaningPitch(transition);
        float headYaw = Mth.rotLerp(transition, target.getPrevHeadYaw(), target.getHeadYaw());
        float bodyYaw = Mth.rotLerp(transition, target.getPrevBodyYaw(), target.getBodyYaw());
        float pitch = Mth.lerp(transition, target.getPrevPitch(), target.getPitch());
        boolean sleeping = state.isSleeping();

        entity.setTransition(transition);
        this.model.setupAnim(entity, sleeping ? 0F : target.getLimbPos(transition), sleeping ? 0F : target.getLimbSpeed(transition),
            target.getAnimationAge(transition), sleeping ? 0F : headYaw - bodyYaw, sleeping ? 0F : pitch);
        entity.setTransition(Float.NaN);
    }
}
