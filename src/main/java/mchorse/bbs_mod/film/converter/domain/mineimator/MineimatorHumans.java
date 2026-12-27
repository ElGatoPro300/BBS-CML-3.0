package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.models.mineimator.MineimatorRig;

import org.joml.Vector3d;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The people of Mine-imator, which are the Steve and the Alex of this mod. */
public final class MineimatorHumans
{
    public static final String NAME = "human";

    /** Only what places the parts. Alex has the arms half a unit closer. */
    private static final String RIG = """
        {"parts": [
            {"name": "body", "position": [0, 12, 0], "bend": {"offset": 6, "end_offset": 6, "size": 10, "part": "upper", "axis": ["x", "y", "z"]}, "parts": [
                {"name": "head", "position": [0, 12, 0], "parts": [{"name": "hat", "position": [0, 0, 0]}]},
                {"name": "right_arm", "position": [-6, 10, 0], "bend": {"offset": -4, "end_offset": 6, "part": "lower", "axis": "x", "direction_min": 0, "invert": true}},
                {"name": "left_arm", "position": [6, 10, 0], "bend": {"offset": -4, "end_offset": 6, "part": "lower", "axis": "x", "direction_min": 0, "invert": true}}
            ]},
            {"name": "right_leg", "position": [-2, 12, 0], "bend": {"offset": -6, "end_offset": 6, "part": "lower", "axis": "x", "direction_min": 0}},
            {"name": "left_leg", "position": [2, 12, 0], "bend": {"offset": -6, "end_offset": 6, "part": "lower", "axis": "x", "direction_min": 0}}
        ]}
        """;

    private static final Map<String, String> NAMES = Map.of(
        "body", "low_body", "head", "head", "hat", "headwear", "right_arm", "right_arm", "left_arm", "left_arm",
        "right_leg", "right_leg", "left_leg", "left_leg"
    );

    private MineimatorHumans()
    {}

    public static MineimatorRig createRig(boolean slim)
    {
        return MineimatorRig.read(slim ? RIG.replace("[-6, 10, 0]", "[-5.5, 10, 0]").replace("[6, 10, 0]", "[5.5, 10, 0]") : RIG);
    }

    /** The model of this mod is drawn a bit smaller, as the game does. */
    public static MineimatorSkeleton.Stand createStand()
    {
        Map<String, Vector3d> pivots = new HashMap<>();

        pivots.put("low_body", new Vector3d(0D, 12D, 0D));
        pivots.put("head", new Vector3d(0D, 24D, 0D));
        pivots.put("headwear", new Vector3d(0D, 28D, 0D));
        pivots.put("right_arm", new Vector3d(6D, 22D, 0D));
        pivots.put("left_arm", new Vector3d(-6D, 22D, 0D));
        pivots.put("right_leg", new Vector3d(2D, 12D, 0D));
        pivots.put("left_leg", new Vector3d(-2D, 12D, 0D));

        return new MineimatorSkeleton.Stand(NAMES, pivots, Map.of("low_body", "torso"), List.of("anchor", "anchor_low", "body", "torso"), 16D / 15D);
    }
}
