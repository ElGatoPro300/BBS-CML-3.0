package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.utils.MathUtils;

/** Engine-independent player queries. Input speeds use blocks/tick; angles use degrees. */
public record PlayerMolangQueries(PlayerAnimationState state, double x, double y, double z,
    double verticalSpeed, double horizontalSpeed, float bodyYaw, float swimAmount, float frameAlpha,
    boolean onGround, boolean sneaking, boolean sprinting)
{
    public static final PlayerMolangQueries DEFAULT = new PlayerMolangQueries(PlayerAnimationState.DEFAULT,
        0D, 0D, 0D, 0D, 0D, 0F, 0F, 0F, false, false, false);

    public void apply(MolangParser parser)
    {
        parser.setValue("query.position_x", this.x);
        parser.setValue("query.position_y", this.y);
        parser.setValue("query.position_z", this.z);
        parser.setValue("query.vertical_speed", this.verticalSpeed * 20D);
        parser.setValue("query.ground_speed_mps", this.horizontalSpeed * 20D);
        parser.setValue("query.body_y_rotation", this.bodyYaw);
        parser.setValue("query.swim_amount", this.swimAmount);
        parser.setValue("query.frame_alpha", MathUtils.clamp(this.frameAlpha, 0F, 1F));
        parser.setValue("query.death_ticks", this.state.deathTicks());
        parser.setValue("query.is_on_ground", this.onGround ? 1D : 0D);
        parser.setValue("query.is_sneaking", this.sneaking ? 1D : 0D);
        parser.setValue("query.is_sprinting", this.sprinting ? 1D : 0D);
        parser.setValue("query.is_alive", this.state.isDead() ? 0D : 1D);
        parser.setValue("query.is_sleeping", this.state.isSleeping() ? 1D : 0D);
        parser.setValue("query.is_swimming", this.state.isSwimming() ? 1D : 0D);
        parser.setValue("query.is_gliding", this.state.isFlying() ? 1D : 0D);
        parser.setValue("query.is_riding", this.state.has(PlayerAnimationState.RIDING) ? 1D : 0D);
        parser.setValue("query.is_in_water", this.state.has(PlayerAnimationState.TOUCHING_WATER) ? 1D : 0D);
        parser.setValue("query.blocking", this.state.has(PlayerAnimationState.USING_ITEM)
            && this.state.useAction().equals("BLOCK") ? 1D : 0D);
        boolean mainHand = this.state.has(PlayerAnimationState.USING_ITEM) && !this.state.has(PlayerAnimationState.USING_OFFHAND);
        parser.setValue("query.main_hand_item_use_duration", mainHand ? Math.max(0, this.state.useTicks()) / 20D : 0D);
    }
}
