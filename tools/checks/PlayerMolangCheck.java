import mchorse.bbs_mod.cubic.CubicModelAnimator;
import mchorse.bbs_mod.cubic.MolangHelper;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.cubic.animation.PlayerMolangQueries;
import mchorse.bbs_mod.math.Constant;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.math.molang.expressions.MolangExpression;
import mchorse.bbs_mod.math.molang.expressions.MolangValue;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import org.joml.Vector3d;

/** Headless checks: real units, state changes, resetting inputs and invalid imported curves. */
public class PlayerMolangCheck
{
    public static void main(String[] args) throws Exception
    {
        MolangParser parser = new MolangParser();
        MolangHelper.registerVars(parser);
        PlayerAnimationState state = new PlayerAnimationState("SWIMMING",
            PlayerAnimationState.USING_ITEM | PlayerAnimationState.RIDING | PlayerAnimationState.TOUCHING_WATER,
            30, 0, 0, 0.7F, 0F, 0F, "BLOCK");
        new PlayerMolangQueries(state, 12D, 64D, -4D, -0.4D, 0.2D, 90F, 0.7F, 0.5F, false, true, true).apply(parser);
        close(parser, "q.vertical_speed", -8D);
        close(parser, "q.ground_speed_mps", 4D);
        close(parser, "q.position_x+q.position_y+q.position_z", 72D);
        close(parser, "q.body_y_rotation", 90D);
        close(parser, "q.swim_amount", 0.7D);
        close(parser, "q.main_hand_item_use_duration", 1.5D);
        close(parser, "q.blocking*q.is_riding*q.is_swimming*q.is_in_water", 1D);
        close(parser, "q.is_alive", 1D);
        PlayerMolangQueries.DEFAULT.apply(parser);
        close(parser, "q.main_hand_item_use_duration+q.blocking+q.is_riding+q.is_in_water+q.vertical_speed", 0D);
        PlayerAnimationState offhand = new PlayerAnimationState("DYING",
            PlayerAnimationState.USING_ITEM | PlayerAnimationState.USING_OFFHAND, 30, 0, 7, 0F, 0F, 0F, "BLOCK");
        new PlayerMolangQueries(offhand, 0D, 0D, 0D, 0D, 0D, 0F, 0F, 2F, false, false, false).apply(parser);
        close(parser, "q.main_hand_item_use_duration+q.is_alive", 0D);
        close(parser, "q.frame_alpha", 1D);
        close(parser, "q.death_ticks", 7D);

        close(parser, "q.in_range(3,3,4)", 1D);
        close(parser, "query.in_range(5,3,4)", 0D);
        close(parser, "math.ease_out_cubic(0,8,0.5)", 7D);
        close(parser, "math.ease_in_out_sine(2,4,0.5)", 3D);
        close(parser, "math.ease_in_expo(0,1,0)", 0D);
        close(parser, "math.ease_in_expo(0,1,1)", 1D);
        close(parser, "math.ease_in_out_back(0,1,0.25)", -0.09968184375D);
        close(parser, "math.ease_in_out_back(0,1,0.75)", 1.09968184375D);
        close(parser, "math.ease_out_cubic(2,4,5)", 4D);

        KeyframeChannel<MolangExpression> x = new KeyframeChannel<>("x", null);
        KeyframeChannel<MolangExpression> y = new KeyframeChannel<>("y", null);
        KeyframeChannel<MolangExpression> z = new KeyframeChannel<>("z", null);
        x.insert(0F, new MolangValue(parser, new Constant(Double.NaN)));
        x.insert(20F, new MolangValue(parser, new Constant(Double.MAX_VALUE)));
        y.insert(0F, new MolangValue(parser, new Constant(4D)));
        Vector3d value = CubicModelAnimator.interpolateList(new Vector3d(), x, y, z, 10F, 1D);
        require(value.isFinite() && value.x == 1D && value.y == 4D && value.z == 1D,
            "Invalid curves damaged valid channels or escaped into a transform");
        System.out.println("PASS: player query units, positions, state transitions, offhand, input reset and finite interpolation");
    }

    private static void close(MolangParser parser, String expression, double expected) throws Exception
    {
        require(Math.abs(parser.parseExpression(expression).get() - expected) < 0.00001D, expression);
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
