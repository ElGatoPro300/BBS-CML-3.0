package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

/** A property of a form that follows something of an object of a project. */
interface MineimatorTrack<T>
{
    BaseValueBasic<T> getProperty();

    MineimatorRecording getRecording();

    /** Keeps what the project says at the frame it is at. */
    void record();

    /** What the property is for the numbers of the recording. */
    T create(double[] value);
}
