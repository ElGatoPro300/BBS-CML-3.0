package mchorse.bbs_mod.film.converter.domain.mineimator;

import org.joml.Matrix4d;
import org.joml.Vector3d;

/** How the wind of a project moves an object that sways with it. Mine-imator moves each corner by itself, and here the whole object goes with the first. */
public final class MineimatorWind
{
    private static final double SPEED = 60D;

    private MineimatorWind()
    {}

    /** Whether the wind moves an object, or one of the parts of a model. */
    public static boolean moves(MineimatorNode node)
    {
        return MineimatorProjectReader.flag(node.timeline.data(), "wind", false);
    }

    /** What it moves the object, in units and in the axes of a model file. */
    public static Matrix4d getSway(MineimatorScene scene, MineimatorNode node)
    {
        double time = node.seconds * SPEED;
        double strength = scene.getSky(MineimatorValue.BG_WIND_STRENGTH) * node.get(MineimatorValue.WIND_INFLUENCE);
        boolean blows = scene.getSky(MineimatorValue.BG_WIND) > 0D;
        double speed = blows ? scene.getSky(MineimatorValue.BG_WIND_SPEED) : 0D;
        double gusts = blows ? scene.getSky(MineimatorValue.BG_WIND_DIRECTIONAL_SPEED) * 0.1D * time : 0D;
        double direction = Math.toRadians(scene.getSky(MineimatorValue.BG_WIND_DIRECTION));
        double gust = getNoise(gusts * 0.075D) * strength * scene.getSky(MineimatorValue.BG_WIND_DIRECTIONAL_STRENGTH);
        Vector3d sway = new Vector3d(Math.sin(time * speed / 5D), Math.sin(time * speed / 7.5D), Math.sin(time * speed / 10D)).mul(strength);

        /* The gusts go along the world, and the rest along the object */
        node.matrix.transformDirection(sway).add(Math.sin(direction) * gust, Math.cos(direction) * gust, 0D);

        return MineimatorPlacement.toFile(new Matrix4d().translation(sway));
    }

    private static double getNoise(double at)
    {
        double turn = at * Math.PI;

        return Math.cos(turn) * Math.cos(turn * 3D) * Math.cos(turn * 5D) * Math.cos(turn * 7D) + Math.sin(turn * 5D) * 0.1D;
    }
}
