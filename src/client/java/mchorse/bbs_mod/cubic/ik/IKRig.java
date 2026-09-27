package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

/**
 * How a solved chain becomes bone rotations, for one kind of skeleton.
 */
interface IKRig
{
    Vector3f restDirection(List<String> chainIds, int i);

    void buildChainOrientations(List<String> chainIds, List<Vector3f> solved, Quaternionf rootParentRotation, float weight, Quaternionf tipTarget, Vector3f stretchGap, Vector3f bendSeed);

    static IKRig of(IModel model)
    {
        if (model instanceof Model cubic)
        {
            return new CubicIKRig(cubic);
        }

        if (model instanceof BOBJModel bobj)
        {
            return new BobjIKRig(bobj);
        }

        return null;
    }

    final class CubicIKRig implements IKRig
    {
        private final Model model;

        private CubicIKRig(Model model)
        {
            this.model = model;
        }

        @Override
        public Vector3f restDirection(List<String> chainIds, int i)
        {
            return ClassicLimbSolver.cubicRestDirection(this.model, chainIds, i);
        }

        @Override
        public void buildChainOrientations(List<String> chainIds, List<Vector3f> solved, Quaternionf rootParentRotation, float weight, Quaternionf tipTarget, Vector3f stretchGap, Vector3f bendSeed)
        {
            ClassicLimbSolver.buildChainOrientations(this.model, chainIds, solved, rootParentRotation, weight, tipTarget, stretchGap, bendSeed);
        }
    }

    final class BobjIKRig implements IKRig
    {
        private final BOBJModel model;

        private BobjIKRig(BOBJModel model)
        {
            this.model = model;
        }

        @Override
        public Vector3f restDirection(List<String> chainIds, int i)
        {
            return ClassicLimbSolver.bobjRestDirection(this.model, chainIds, i);
        }

        @Override
        public void buildChainOrientations(List<String> chainIds, List<Vector3f> solved, Quaternionf rootParentRotation, float weight, Quaternionf tipTarget, Vector3f stretchGap, Vector3f bendSeed)
        {
            ClassicLimbSolver.buildChainOrientationsBobj(this.model, chainIds, solved, rootParentRotation, weight, tipTarget, stretchGap, bendSeed);
        }
    }
}
