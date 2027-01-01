package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationEntity;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationRenderState;
import mchorse.bbs_mod.forms.entities.IEntity;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;

/** The body the game poses a player with. */
public final class PlayerBiped
{
    public final ModelPart head;
    public final ModelPart body;
    public final ModelPart rightArm;
    public final ModelPart leftArm;
    public final ModelPart rightLeg;
    public final ModelPart leftLeg;

    private final HumanoidModel<PlayerAnimationRenderState> model = new HumanoidModel<>(HumanoidModel.createMesh(CubeDeformation.NONE, 0F).getRoot().bake(64, 64));
    private final PlayerAnimationRenderState state = new PlayerAnimationRenderState();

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
        this.state.prepare(entity, target, transition);
        this.state.isCrouching = crouching;
        this.model.setupAnim(this.state);
    }
}
