package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.Arrays;

/** A point of a path of a project, which is an object with keyframes of its own there and has a track of its own here. */
final class MineimatorPoint implements MineimatorTrack<Transform>
{
    private final MineimatorCurve curve;
    private final int index;
    private final MineimatorRecording recording;

    MineimatorPoint(MineimatorCurve curve, MineimatorNode node, int index)
    {
        this.curve = curve;
        this.index = index;
        this.recording = MineimatorRecording.ofPoint(node);
    }

    MineimatorCurve getCurve()
    {
        return this.curve;
    }

    @Override
    public BaseValueBasic<Transform> getProperty()
    {
        return this.curve.getForm().points.getList().get(this.index).point;
    }

    @Override
    public MineimatorRecording getRecording()
    {
        return this.recording;
    }

    @Override
    public void record()
    {
        double[] points = this.curve.getNumbers();
        int from = this.index * MineimatorCurve.NUMBERS;

        this.recording.add(points == null ? this.recording.getLast() : Arrays.copyOfRange(points, from, from + MineimatorCurve.NUMBERS));
    }

    @Override
    public Transform create(double[] value)
    {
        return MineimatorCurve.createPoint(value, 0).transform;
    }
}
